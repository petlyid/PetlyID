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
import se.petly.petlyid.pet.Species;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/**
 * The step-by-step form for a pet's information: 1 the pet (the activate page for a new tag),
 * 2 photo, 3 breed and description, 4 contact, 5 review. Each step saves only its own
 * fields; name, species and phone are required.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class PetStepsTest {

    @Autowired MockMvc mvc;
    @Autowired AppUserRepository users;
    @Autowired PetRepository pets;

    @BeforeEach
    void setUp() {
        AppUser anna = users.save(new AppUser("anna@test.se", "{noop}secret-password", Role.OWNER));
        users.save(new AppUser("bob@test.se", "{noop}secret-password", Role.OWNER));
        Pet bella = new Pet("BELLA234");
        bella.setOwner(anna);
        bella.setPetName("Bella");
        pets.save(bella);
    }

    private long version() {
        return pets.findById("BELLA234").orElseThrow().getVersion();
    }

    private MockHttpServletRequestBuilder step(int n) {
        return post("/pets/BELLA234/steps/" + n).with(csrf()).with(user("anna@test.se").roles("OWNER"))
                .param("version", String.valueOf(version()));
    }

    @Test
    void doneScreenAfterActivatingLeadsToThePhotoStep() throws Exception {
        mvc.perform(get("/my/added/BELLA234").with(user("anna@test.se").roles("OWNER")))
                .andExpect(content().string(containsString("/pets/BELLA234/steps/2")));
    }

    @Test
    void activatingNeedsNameSpeciesAndPhone() throws Exception {
        pets.save(new Pet("FREE2345"));
        mvc.perform(get("/my/claim/FREE2345").with(user("anna@test.se").roles("OWNER")))
                .andExpect(content().string(allOf(containsString("Steg 1 av 5"), containsString("contactPhone"))));
        mvc.perform(post("/my/claim/FREE2345").with(csrf()).with(user("anna@test.se").roles("OWNER"))
                        .param("petName", "Rex"))
                .andExpect(status().isOk())
                .andExpect(content().string(allOf(
                        containsString("Välj vilket slags djur det är"),
                        containsString("Fyll i ditt telefonnummer"))));
        assertThat(pets.findById("FREE2345").orElseThrow().isClaimed()).isFalse();

        mvc.perform(post("/my/claim/FREE2345").with(csrf()).with(user("anna@test.se").roles("OWNER"))
                        .param("petName", "Rex").param("species", "DOG").param("contactPhone", " 070-111 22 33 "))
                .andExpect(redirectedUrl("/my/added/FREE2345"));
        Pet rex = pets.findById("FREE2345").orElseThrow();
        assertThat(rex.getSpecies()).isEqualTo(Species.DOG);
        assertThat(rex.getContactPhone()).isEqualTo("070-111 22 33");
    }

    @Test
    void eachStepShowsTheProgressBar() throws Exception {
        for (int i = 1; i <= 5; i++) {
            mvc.perform(get("/pets/BELLA234/steps/" + i).with(user("anna@test.se").roles("OWNER")))
                    .andExpect(status().isOk())
                    .andExpect(view().name("pet-steps"))
                    .andExpect(content().string(allOf(
                            containsString("Steg " + i + " av 5"),
                            containsString("aria-current=\"step\""))));
        }
        mvc.perform(get("/pets/BELLA234/steps/6").with(user("anna@test.se").roles("OWNER")))
                .andExpect(status().isNotFound());
    }

    @Test
    void stepOneNeedsNameSpeciesAndPhone() throws Exception {
        mvc.perform(step(1).param("petName", "Bella"))
                .andExpect(status().isOk())
                .andExpect(view().name("pet-steps"))
                .andExpect(content().string(allOf(
                        containsString("Välj vilket slags djur det är"),
                        containsString("Fyll i ditt telefonnummer"))));
        assertThat(pets.findById("BELLA234").orElseThrow().getSpecies()).isNull();

        mvc.perform(step(1).param("petName", "Bella").param("species", "DOG").param("contactPhone", "070-123 45 67"))
                .andExpect(redirectedUrl("/pets/BELLA234/steps/2"));
        Pet saved = pets.findById("BELLA234").orElseThrow();
        assertThat(saved.getSpecies()).isEqualTo(Species.DOG);
        assertThat(saved.getContactPhone()).isEqualTo("070-123 45 67");
    }

    @Test
    void aStepOnlyChangesItsOwnFields() throws Exception {
        mvc.perform(step(3).param("breed", "Labrador").param("description", "Snäll")
                        .param("petName", "Hacked").param("contactPhone", "000"))
                .andExpect(redirectedUrl("/pets/BELLA234/steps/4"));
        Pet saved = pets.findById("BELLA234").orElseThrow();
        assertThat(saved.getBreed()).isEqualTo("Labrador");
        assertThat(saved.getDescription()).isEqualTo("Snäll");
        assertThat(saved.getPetName()).isEqualTo("Bella");
        assertThat(saved.getContactPhone()).isNull();
    }

    @Test
    void contactStepShowsEverythingFilledInAndTheSecondPerson() throws Exception {
        Pet bella = pets.findById("BELLA234").orElseThrow();
        bella.setContactPhone("070-123 45 67");
        pets.save(bella);
        mvc.perform(get("/pets/BELLA234/steps/4").with(user("anna@test.se").roles("OWNER")))
                .andExpect(content().string(allOf(
                        containsString("070-123 45 67"), not(containsString("role=\"switch\"")),
                        containsString("Det du fyller i här syns för alla som skannar brickan."),
                        containsString("secondContactPhone"),
                        not(containsString("contactEmail")))));
        mvc.perform(step(4).param("contactName", "Anna")
                        .param("contactAddress", "Storgatan 1").param("contactPostcode", "123 45").param("contactCity", "Lund")
                        .param("contactEmail", "anna@example.se") // pets have no email any more: ignored
                        .param("secondContactName", "Erik").param("secondContactPhone", "070-765 43 21"))
                .andExpect(redirectedUrl("/pets/BELLA234/steps/5"));
        Pet saved = pets.findById("BELLA234").orElseThrow();
        assertThat(saved.getContactName()).isEqualTo("Anna");
        assertThat(saved.getSecondContactName()).isEqualTo("Erik");
        assertThat(saved.getSecondContactPhone()).isEqualTo("070-765 43 21");

        mvc.perform(get("/t/BELLA234"))
                .andExpect(content().string(allOf(
                        containsString("tel:070-765 43 21"),
                        containsString("eller Erik</p>"),
                        containsString("aria-label=\"Ring Erik, 070-765 43 21\""),
                        not(containsString("anna@example.se")),
                        containsString("Kontakta min ägare Anna</span>"),
                        containsString("Storgatan 1"))));
    }

    @Test
    void optionalStepsHaveOneButtonThatWorksWhenEmpty() throws Exception {
        for (int i = 2; i <= 4; i++) {
            mvc.perform(get("/pets/BELLA234/steps/" + i).with(user("anna@test.se").roles("OWNER")))
                    .andExpect(content().string(not(containsString("Hoppa över"))));
            mvc.perform(step(i))
                    .andExpect(redirectedUrl("/pets/BELLA234/steps/" + (i + 1)));
        }
    }

    @Test
    void lastStepPreviewsThePetPageWithAcceptAndChange() throws Exception {
        Pet bella = pets.findById("BELLA234").orElseThrow();
        bella.setContactPhone("070-123 45 67");
        bella.setContactAddress("Storgatan 1");
        bella.setDescription("Snäll och lite blyg");
        pets.save(bella);
        mvc.perform(get("/pets/BELLA234/steps/5").with(user("anna@test.se").roles("OWNER")))
                .andExpect(content().string(allOf(
                        containsString("Förhandsvisning"),
                        containsString("Hej! Jag heter"),
                        containsString("070-123 45 67"),
                        containsString("Storgatan 1"),
                        containsString("Om mig"),
                        containsString("Snäll och lite blyg"),
                        not(containsString("href=\"tel:")), // the call buttons in the preview don't dial
                        not(containsString("/pets/BELLA234/edit\"")), // no owner's pen in the preview
                        containsString("href=\"/pets/BELLA234/steps/done\">Ser bra ut!</a>"),
                        containsString("href=\"/pets/BELLA234/steps/review\">Ändra uppgifter</a>"))));
        mvc.perform(get("/pets/BELLA234/steps/done").with(user("anna@test.se").roles("OWNER")))
                .andExpect(content().string(containsString("Klart! Nu har Bella en egen sida")));
    }

    @Test
    void changeOnThePreviewListsTheDetailsAndSavingComesBackToTheList() throws Exception {
        Pet bella = pets.findById("BELLA234").orElseThrow();
        bella.setContactPhone("070-123 45 67");
        pets.save(bella);
        mvc.perform(get("/pets/BELLA234/steps/review").with(user("anna@test.se").roles("OWNER")))
                .andExpect(content().string(allOf(
                        containsString("Vad vill du ändra?"),
                        containsString("/pets/BELLA234/steps/3?back=review"),
                        containsString("/pets/BELLA234/steps/4?back=review"),
                        containsString("href=\"/pets/BELLA234/steps/5\">Klar</a>"))));
        mvc.perform(get("/pets/BELLA234/steps/3?back=review").with(user("anna@test.se").roles("OWNER")))
                .andExpect(content().string(allOf(
                        containsString("name=\"back\" value=\"review\""),
                        containsString(">Spara</button>"))));
        mvc.perform(post("/pets/BELLA234/steps/3").with(csrf()).with(user("anna@test.se").roles("OWNER"))
                        .param("version", String.valueOf(version())).param("back", "review")
                        .param("description", "Snäll"))
                .andExpect(redirectedUrl("/pets/BELLA234/steps/review"));
        assertThat(pets.findById("BELLA234").orElseThrow().getDescription()).isEqualTo("Snäll");
    }

    @Test
    void staleFormIsNotSaved() throws Exception {
        mvc.perform(post("/pets/BELLA234/steps/3").with(csrf()).with(user("anna@test.se").roles("OWNER"))
                        .param("version", String.valueOf(version() - 1)).param("description", "Old"))
                .andExpect(status().isOk())
                .andExpect(view().name("pet-steps"));
        assertThat(pets.findById("BELLA234").orElseThrow().getDescription()).isNull();
    }

    @Test
    void onlyTheOwnerCanUseTheSteps() throws Exception {
        mvc.perform(get("/pets/BELLA234/steps/1").with(user("bob@test.se").roles("OWNER")))
                .andExpect(status().isForbidden());
        mvc.perform(post("/pets/BELLA234/steps/3").with(csrf()).with(user("bob@test.se").roles("OWNER"))
                        .param("description", "Mine now"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/pets/BELLA234/steps/1")).andExpect(status().is3xxRedirection());
    }

    @Test
    void photoStepComesBackToItself() throws Exception {
        mvc.perform(get("/pets/BELLA234/steps/2").with(user("anna@test.se").roles("OWNER")))
                .andExpect(content().string(containsString("from=steps")));
        mvc.perform(post("/pets/BELLA234/photo/remove").param("from", "steps").with(csrf())
                        .with(user("anna@test.se").roles("OWNER")))
                .andExpect(redirectedUrl("/pets/BELLA234/steps/2#photo"));
        mvc.perform(post("/pets/BELLA234/photo/remove").param("from", "https://evil.example").with(csrf())
                        .with(user("anna@test.se").roles("OWNER")))
                .andExpect(redirectedUrl("/pets/BELLA234/edit#photo"));
    }

    @Test
    void phoneNumbersMustLookLikePhoneNumbers() throws Exception {
        mvc.perform(step(1).param("petName", "Bella").param("species", "DOG").param("contactPhone", "ring mig"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Skriv ett telefonnummer med 10 siffror")));
        mvc.perform(step(4).param("secondContactPhone", "12"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Skriv ett telefonnummer med 10 siffror")));
        // Exactly 10 digits (Febo, after QA): no +46, no 11-digit or landline numbers
        for (String wrong : new String[]{"+46 70 123 45 67", "070-123 45 678", "08-12 34 56"}) {
            mvc.perform(step(1).param("petName", "Bella").param("species", "DOG").param("contactPhone", wrong))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("Skriv ett telefonnummer med 10 siffror")));
        }
        mvc.perform(step(1).param("petName", "Bella").param("species", "DOG").param("contactPhone", "(070)-123 45 67"))
                .andExpect(redirectedUrl("/pets/BELLA234/steps/2"));
    }
    @Test
    void contactStepNeedsPostcodeAndTownWithTheStreet() throws Exception {
        mvc.perform(step(4).param("contactAddress", "Storgatan 1"))
                .andExpect(status().isOk())
                .andExpect(content().string(allOf(containsString("Fyll i postnummer"), containsString("Fyll i ort"))));
        assertThat(pets.findById("BELLA234").orElseThrow().getContactAddress()).isNull();
    }

    @Test
    void anOldOneLineAddressDoesNotStopTheOtherSteps() throws Exception {
        Pet pet = pets.findById("BELLA234").orElseThrow();
        pet.setContactAddress("Storgatan 1");
        pets.saveAndFlush(pet);
        mvc.perform(step(3).param("breed", "Labrador"))
                .andExpect(redirectedUrl("/pets/BELLA234/steps/4"));
    }
}
