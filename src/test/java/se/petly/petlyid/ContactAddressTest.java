package se.petly.petlyid;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import se.petly.petlyid.pet.Pet;
import se.petly.petlyid.pet.PetRepository;
import se.petly.petlyid.user.AppUser;
import se.petly.petlyid.user.AppUserRepository;
import se.petly.petlyid.user.Role;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Owners can add their home address to the tag: street, postcode and town. The phone number is
 * required; the address is optional, but all three parts or none (Febo).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ContactAddressTest {

    @Autowired MockMvc mvc;
    @Autowired AppUserRepository users;
    @Autowired PetRepository pets;

    @BeforeEach
    void setUp() {
        AppUser anna = users.save(new AppUser("anna@test.se", "{noop}secret-password", Role.OWNER));
        Pet pet = new Pet("BELLA234");
        pet.setOwner(anna);
        pet.setPetName("Bella");
        pets.save(pet);
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder save() {
        return post("/pets/BELLA234/edit").with(csrf()).with(user("anna@test.se").roles("OWNER"))
                .param("version", "0").param("petName", "Bella");
    }

    @Test
    void phoneIsRequired() throws Exception {
        mvc.perform(save().param("contactAddress", "Storgatan 1"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Fyll i ditt telefonnummer, så att den som hittar ditt djur kan nå dig.")));
        assertThat(pets.findById("BELLA234").orElseThrow().getContactAddress()).isNull();
    }

    @Test
    void savedAddressIsShownOnTheTagPage() throws Exception {
        mvc.perform(save().param("contactPhone", "070-123 45 67").param("contactAddress", "Storgatan 1")
                        .param("contactPostcode", "12345").param("contactCity", "Staden"))
                .andExpect(redirectedUrl("/pets/BELLA234/edit"));
        Pet saved = pets.findById("BELLA234").orElseThrow();
        assertThat(saved.getContactAddress()).isEqualTo("Storgatan 1");
        assertThat(saved.getContactPostcode()).isEqualTo("123 45"); // always saved with the space
        assertThat(saved.getContactCity()).isEqualTo("Staden");
        mvc.perform(get("/t/BELLA234")).andExpect(content().string(
                containsString("<span>Storgatan 1</span><span>123 45 Staden</span>")));
    }

    @Test
    void addressIsTooLongOver40Characters() throws Exception {
        mvc.perform(save().param("contactPhone", "070").param("contactAddress", "x".repeat(41)))
                .andExpect(status().isOk());
        assertThat(pets.findById("BELLA234").orElseThrow().getContactAddress()).isNull();
    }

    @Test
    void streetWithoutPostcodeAndTownIsRefused() throws Exception {
        mvc.perform(save().param("contactPhone", "070-123 45 67").param("contactAddress", "Storgatan 1"))
                .andExpect(status().isOk())
                .andExpect(content().string(allOf(containsString("<span class=\"field-error\">Fyll i postnummer</span>"),
                        containsString("<span class=\"field-error\">Fyll i ort</span>"),
                        not(containsString("<span class=\"field-error\">Fyll i gatuadress</span>")))));
        assertThat(pets.findById("BELLA234").orElseThrow().getContactAddress()).isNull();
    }

    @Test
    void postcodeAndTownWithoutStreetAreRefused() throws Exception {
        mvc.perform(save().param("contactPhone", "070-123 45 67").param("contactPostcode", "123 45").param("contactCity", "Lund"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Fyll i gatuadress")));
        assertThat(pets.findById("BELLA234").orElseThrow().getContactPostcode()).isNull();
    }

    @Test
    void postcodeMustBeFiveDigits() throws Exception {
        for (String wrong : new String[]{"1234", "123456", "12 345", "abc12"}) {
            mvc.perform(save().param("contactPhone", "070-123 45 67").param("contactAddress", "Storgatan 1")
                            .param("contactPostcode", wrong).param("contactCity", "Lund"))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("Postnumret ska ha fem siffror, till exempel 123 45")));
        }
        assertThat(pets.findById("BELLA234").orElseThrow().getContactPostcode()).isNull();
    }

    @Test
    void noAddressAtAllIsFine() throws Exception {
        mvc.perform(save().param("contactPhone", "070-123 45 67").param("contactAddress", " ")
                        .param("contactPostcode", "").param("contactCity", ""))
                .andExpect(redirectedUrl("/pets/BELLA234/edit"));
    }

    @Test
    void anOldOneLineAddressMustGetPostcodeAndTownOnTheNextSave() throws Exception {
        Pet pet = pets.findById("BELLA234").orElseThrow();
        pet.setContactPhone("070-123 45 67");
        pet.setContactAddress("Storgatan 1");
        pets.saveAndFlush(pet);
        // still shown on the tag page as it is
        mvc.perform(get("/t/BELLA234")).andExpect(content().string(containsString("<span>Storgatan 1</span>")));
        mvc.perform(save().param("contactPhone", "070-123 45 67").param("contactAddress", "Storgatan 1"))
                .andExpect(content().string(containsString("Fyll i postnummer")));
    }

    @Test
    void theAddressFieldsTellTheBrowserTheRule() throws Exception {
        String page = mvc.perform(get("/pets/BELLA234/edit").with(user("anna@test.se").roles("OWNER")))
                .andReturn().getResponse().getContentAsString();
        assertThat(page).contains("autocomplete=\"postal-code\"", "autocomplete=\"address-level2\"",
                "data-required=\"Fyll i postnummer\"", "data-required=\"Fyll i ort\"", "data-required=\"Fyll i gatuadress\"");
        assertThat(page.split("data-together=\"address\"", -1)).hasSize(4); // street, postcode, town
    }

    @Test
    void erasingOwnerDataClearsTheAddress() {
        Pet pet = pets.findById("BELLA234").orElseThrow();
        pet.setContactAddress("Storgatan 1");
        pet.setContactPostcode("123 45");
        pet.setContactCity("Staden");
        pet.eraseOwnerData();
        assertThat(pet.getContactAddress()).isNull();
        assertThat(pet.getContactPostcode()).isNull();
        assertThat(pet.getContactCity()).isNull();
    }
}
