package se.petly.petlyid;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import se.petly.petlyid.pet.Pet;
import se.petly.petlyid.pet.PetPhoto;
import se.petly.petlyid.pet.PetPhotoRepository;
import se.petly.petlyid.pet.PetRepository;
import se.petly.petlyid.pet.PetStatus;
import se.petly.petlyid.pet.Species;
import se.petly.petlyid.user.AppUser;
import se.petly.petlyid.user.AppUserRepository;
import se.petly.petlyid.user.Role;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * An owner disconnects their own tag (e.g. to give it away): everything about the pet is erased,
 * the tag can be activated again, a lost pet must be marked found first, and after the last tag
 * the owner is asked whether to delete their account too.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class DisconnectTagTest {

    private static final String PASSWORD = "anna-password-123";

    @Autowired MockMvc mvc;
    @Autowired AppUserRepository users;
    @Autowired PetRepository pets;
    @Autowired PetPhotoRepository photos;
    @Autowired PasswordEncoder encoder;
    @Autowired EntityManager em;

    @BeforeEach
    void setUp() {
        AppUser anna = users.save(new AppUser("anna@test.se", encoder.encode(PASSWORD), Role.OWNER));
        AppUser bertil = users.save(new AppUser("bertil@test.se", encoder.encode(PASSWORD), Role.OWNER));
        users.save(new AppUser("admin@test.se", encoder.encode(PASSWORD), Role.ADMIN));

        pets.save(pet("BELLA234", anna, "Bella"));
        pets.save(pet("REXX2345", bertil, "Rex"));
        pets.save(pet("MAJA2345", bertil, "Maja"));
        PetPhoto photo = new PetPhoto("BELLA234");
        photo.replace(new byte[] {1, 2, 3});
        photos.save(photo);
        commit();
    }

    private static Pet pet(String code, AppUser owner, String name) {
        Pet pet = new Pet(code);
        pet.setOwner(owner);
        pet.setPetName(name);
        pet.setSpecies(Species.DOG);
        pet.setContactPhone("070-123 45 67");
        return pet;
    }

    private void commit() {
        em.flush();
        em.clear();
    }

    private void markLost(String code) {
        Pet pet = pets.findById(code).orElseThrow();
        pet.markLost();
        pets.save(pet);
        commit();
    }

    // ---------- the button and the confirm page ----------

    @Test
    @WithMockUser(username = "anna@test.se", roles = "OWNER")
    void editPageHasTheButton() throws Exception {
        mvc.perform(get("/pets/BELLA234/edit"))
                .andExpect(content().string(allOf(
                        containsString("Ge bort brickan"),
                        containsString("href=\"/pets/BELLA234/disconnect\""))));
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void adminEditingSomeoneElsesPetGetsNoButton() throws Exception {
        mvc.perform(get("/pets/BELLA234/edit"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("/pets/BELLA234/disconnect"))));
        mvc.perform(get("/pets/BELLA234/disconnect")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "anna@test.se", roles = "OWNER")
    void confirmPageSaysNothingIsKeptAndChangesNothing() throws Exception {
        mvc.perform(get("/pets/BELLA234/disconnect"))
                .andExpect(status().isOk())
                .andExpect(content().string(allOf(
                        containsString("Koppla bort brickan?"),
                        containsString("Allt om Bella raderas och sparas inte."),
                        containsString("Det går inte att ångra"),
                        containsString("name=\"password\""))));
        commit();
        assertThat(pets.findById("BELLA234").orElseThrow().getPetName()).isEqualTo("Bella");
    }

    @Test
    @WithMockUser(username = "bertil@test.se", roles = "OWNER")
    void cantDisconnectSomeoneElsesTag() throws Exception {
        mvc.perform(get("/pets/BELLA234/disconnect")).andExpect(status().isForbidden());
        mvc.perform(post("/pets/BELLA234/disconnect").with(csrf()).param("password", PASSWORD))
                .andExpect(status().isForbidden());
        commit();
        assertThat(pets.findById("BELLA234").orElseThrow().getPetName()).isEqualTo("Bella");
    }

    // ---------- disconnecting ----------

    @Test
    @WithMockUser(username = "anna@test.se", roles = "OWNER")
    void wrongPasswordChangesNothing() throws Exception {
        mvc.perform(post("/pets/BELLA234/disconnect").with(csrf()).param("password", "nope"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Fel lösenord")));
        commit();
        assertThat(pets.findById("BELLA234").orElseThrow().getOwner()).isNotNull();
    }

    @Test
    @WithMockUser(username = "anna@test.se", roles = "OWNER")
    void lastTagErasesEverythingAndAsksAboutTheAccount() throws Exception {
        mvc.perform(post("/pets/BELLA234/disconnect").with(csrf()).param("password", PASSWORD))
                .andExpect(redirectedUrl("/my/disconnected"))
                .andExpect(flash().attribute("name", "Bella"));
        commit();

        Pet tag = pets.findById("BELLA234").orElseThrow();
        assertThat(tag.getStatus()).isEqualTo(PetStatus.ACTIVE);
        assertThat(tag.getOwner()).isNull();
        assertThat(tag.getPetName()).isNull();
        assertThat(tag.getContactPhone()).isNull();
        assertThat(photos.existsById("BELLA234")).isFalse();
        assertThat(users.findByEmailIgnoreCase("anna@test.se")).isPresent(); // the account stays

        mvc.perform(get("/my/disconnected"))
                .andExpect(status().isOk())
                .andExpect(content().string(allOf(
                        containsString("Vill du radera kontot också?"),
                        containsString("href=\"/my/delete\""),
                        containsString("Nej, behåll kontot"))));
    }

    @Test
    @WithMockUser(username = "bertil@test.se", roles = "OWNER")
    void withMoreTagsLeftItGoesBackToMyPets() throws Exception {
        mvc.perform(post("/pets/REXX2345/disconnect").with(csrf()).param("password", PASSWORD))
                .andExpect(redirectedUrl("/my/pets"))
                .andExpect(flash().attribute("message", "Brickan är bortkopplad och uppgifterna om Rex är raderade."));
        commit();
        assertThat(pets.findById("REXX2345").orElseThrow().getOwner()).isNull();
        assertThat(pets.findById("MAJA2345").orElseThrow().getPetName()).isEqualTo("Maja");

        // The account question is only for someone with no tags left
        mvc.perform(get("/my/disconnected")).andExpect(redirectedUrl("/my/pets"));
    }

    // ---------- lost ----------

    @Test
    @WithMockUser(username = "anna@test.se", roles = "OWNER")
    void lostPetCantBeDisconnected() throws Exception {
        markLost("BELLA234");

        mvc.perform(get("/pets/BELLA234/disconnect"))
                .andExpect(status().isOk())
                .andExpect(content().string(allOf(
                        containsString("Slå av Försvunnen först"),
                        containsString("Bella är anmäld som försvunnen"),
                        containsString("href=\"/pets/BELLA234/edit#lost\""),
                        not(containsString("name=\"password\"")))));

        mvc.perform(post("/pets/BELLA234/disconnect").with(csrf()).param("password", PASSWORD))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Slå av Försvunnen först")));
        commit();
        assertThat(pets.findById("BELLA234").orElseThrow().getPetName()).isEqualTo("Bella");
    }
}
