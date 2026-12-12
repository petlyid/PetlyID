package se.petly.petlyid;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import se.petly.petlyid.pet.Pet;
import se.petly.petlyid.pet.PetRepository;
import se.petly.petlyid.user.AppUser;
import se.petly.petlyid.user.AppUserRepository;
import se.petly.petlyid.user.Role;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * spring.jpa.open-in-view=false: pages are drawn after the database transaction has ended,
 * so everything they show must be loaded by then (no lazy loading in a template).
 * Not @Transactional like the other tests, because a test transaction would keep the session
 * open and hide exactly that mistake. Cleans up after itself instead.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class NoOpenInViewTest {

    @Autowired MockMvc mvc;
    @Autowired AppUserRepository users;
    @Autowired PetRepository pets;

    @BeforeEach
    void setUp() {
        cleanUp();
        AppUser owner = users.save(new AppUser("osiv-owner@test.se", "{noop}secret-password", Role.OWNER));
        users.save(new AppUser("osiv-admin@test.se", "{noop}secret-password", Role.ADMIN));
        Pet pet = new Pet("OSIVAAAA");
        pet.setOwner(owner);
        pet.setPetName("Bella");
        pets.save(pet);
    }

    @AfterEach
    void cleanUp() {
        pets.findById("OSIVAAAA").ifPresent(pets::delete);
        users.findByEmailIgnoreCase("osiv-owner@test.se").ifPresent(users::delete);
        users.findByEmailIgnoreCase("osiv-admin@test.se").ifPresent(users::delete);
    }

    @Test
    @WithMockUser(username = "osiv-admin@test.se", roles = "ADMIN")
    void adminPagesShowTheOwnersEmail() throws Exception {
        mvc.perform(get("/admin").param("show", "linked"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("osiv-owner@test.se")));
        long version = pets.findById("OSIVAAAA").orElseThrow().getVersion();
        mvc.perform(get("/admin/tags/OSIVAAAA/release").param("version", String.valueOf(version)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("osiv-owner@test.se")));
    }

    @Test
    @WithMockUser(username = "osiv-owner@test.se", roles = "OWNER")
    void ownerPagesWork() throws Exception {
        mvc.perform(get("/my/pets")).andExpect(status().isOk()).andExpect(content().string(containsString("Bella")));
        mvc.perform(get("/pets/OSIVAAAA/edit")).andExpect(status().isOk());
        mvc.perform(get("/pets/OSIVAAAA/steps/2")).andExpect(status().isOk());
        mvc.perform(get("/t/OSIVAAAA")).andExpect(status().isOk()).andExpect(content().string(containsString("Bella")));
    }
}
