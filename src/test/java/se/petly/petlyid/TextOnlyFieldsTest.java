package se.petly.petlyid;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import se.petly.petlyid.pet.Pet;
import se.petly.petlyid.pet.PetRepository;
import se.petly.petlyid.user.AppUser;
import se.petly.petlyid.user.AppUserRepository;
import se.petly.petlyid.user.Role;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/**
 * Febo: the text fields on the pet take at most 40 characters and hold only text, except the
 * description ("Beskrivning"), which is free text. Names and the breed take letters only;
 * the address also takes digits. The phone numbers keep their own rule.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class TextOnlyFieldsTest {

    private static final String LETTERS_ONLY = "Skriv bara bokstäver, utan siffror eller specialtecken";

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
        pets.save(new Pet("FREE2345"));
    }

    private MockHttpServletRequestBuilder save() {
        return post("/pets/BELLA234/edit").with(csrf()).with(user("anna@test.se").roles("OWNER"))
                .param("version", "0").param("contactPhone", "070-123 45 67");
    }

    @Test
    void ordinaryNamesAndAddressesAreSaved() throws Exception {
        mvc.perform(save().param("petName", "Åsa-Märta").param("breed", "Blandras, terrier")
                        .param("contactName", "Siobhán O'Brien").param("secondContactName", "Dr. Zoë Ek")
                        .param("contactAddress", "Storgatan 12 B").param("contactPostcode", "123 45").param("contactCity", "Upplands Väsby")
                        .param("description", "Född 2019! Tål inte nötter :) <3"))
                .andExpect(redirectedUrl("/pets/BELLA234/edit"));
        Pet pet = pets.findById("BELLA234").orElseThrow();
        assertThat(pet.getPetName()).isEqualTo("Åsa-Märta");
        assertThat(pet.getBreed()).isEqualTo("Blandras, terrier");
        assertThat(pet.getContactName()).isEqualTo("Siobhán O'Brien");
        assertThat(pet.getSecondContactName()).isEqualTo("Dr. Zoë Ek");
        assertThat(pet.getContactAddress()).isEqualTo("Storgatan 12 B");
        assertThat(pet.getContactCity()).isEqualTo("Upplands Väsby");
        assertThat(pet.getDescription()).isEqualTo("Född 2019! Tål inte nötter :) <3");
    }

    @Test
    void digitsAndSymbolsInNamesAreRefusedWithAMessage() throws Exception {
        mvc.perform(save().param("petName", "Bella2").param("breed", "Lab <b>")
                        .param("contactName", "Anna@home").param("secondContactName", "Per 😀"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(LETTERS_ONLY)));
        assertThat(pets.findById("BELLA234").orElseThrow().getPetName()).isEqualTo("Bella");
    }

    @Test
    void symbolsInTheAddressAreRefusedWithAMessage() throws Exception {
        mvc.perform(save().param("petName", "Bella").param("contactAddress", "<script>alert(1)</script>"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(
                        "Adressen kan bara innehålla bokstäver, siffror och vanliga skiljetecken")));
        assertThat(pets.findById("BELLA234").orElseThrow().getContactAddress()).isNull();
    }

    @Test
    void theActivatePageRefusesDigitsInTheName() throws Exception {
        mvc.perform(post("/my/claim/FREE2345").with(csrf()).with(user("anna@test.se").roles("OWNER"))
                        .param("petName", "Rex 2").param("species", "DOG").param("contactPhone", "070-000 00 00"))
                .andExpect(status().isOk())
                .andExpect(view().name("claim"))
                .andExpect(content().string(containsString(LETTERS_ONLY)));
        assertThat(pets.findById("FREE2345").orElseThrow().getOwner()).isNull();
    }

    @Test
    void everyTextFieldOnTheEditPageHasItsLimitAndChecksTheLetters() throws Exception {
        String page = mvc.perform(get("/pets/BELLA234/edit").with(user("anna@test.se").roles("OWNER")))
                .andReturn().getResponse().getContentAsString();
        for (String id : new String[]{"petName", "breed", "speciesOther", "contactName", "secondContactName", "contactAddress"}) {
            String tag = field(page, id);
            int expected = switch (id) {
                case "petName", "speciesOther" -> 20;
                case "breed" -> 30;
                case "contactName", "secondContactName" -> 15;
                default -> 40; // the address
            };
            assertThat(maxlength(tag)).as(id).isEqualTo(expected);
            assertThat(tag).as(id).contains("pattern=\"[\\p{L}");
        }
        assertThat(field(page, "description")).doesNotContain("pattern=");
    }

    private static int maxlength(String tag) {
        Matcher m = Pattern.compile("maxlength=\"(\\d+)\"").matcher(tag);
        assertThat(m.find()).isTrue();
        return Integer.parseInt(m.group(1));
    }

    /** The whole tag of the input or textarea with this id. */
    private static String field(String page, String id) {
        int at = page.indexOf("id=\"" + id + "\"");
        assertThat(at).as(id).isPositive();
        int start = Math.max(page.lastIndexOf("<input", at), page.lastIndexOf("<textarea", at));
        return page.substring(start, page.indexOf(">", at));
    }
}
