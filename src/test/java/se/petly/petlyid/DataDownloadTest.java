package se.petly.petlyid;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import jakarta.persistence.metamodel.Attribute;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import se.petly.petlyid.pet.Pet;
import se.petly.petlyid.pet.PetRepository;
import se.petly.petlyid.pet.PictureBackground;
import se.petly.petlyid.pet.Species;
import se.petly.petlyid.user.AppUser;
import se.petly.petlyid.user.AppUserRepository;
import se.petly.petlyid.user.Role;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * GDPR right of access: "Download my data" must hold everything Petly ID stores about the
 * owner, and nothing about anyone else. GdprTest checks the zip itself; this checks that
 * every detail an owner can fill in is in the file, and that a new column can't be added
 * to a pet or an account without someone deciding whether it belongs in the download.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class DataDownloadTest {

    /** Pet columns deliberately left out of the download, and why. */
    private static final Set<String> PET_LEFT_OUT = Set.of(
            "owner",      // that is the owner themselves, already under "account"
            "version");   // internal counter for saving, not about the owner

    /** Account columns deliberately left out of the download, and why. */
    private static final Set<String> ACCOUNT_LEFT_OUT = Set.of(
            "id",                 // internal row number
            "publicId",           // random id used in admin links, says nothing about the owner
            "version",            // internal counter for saving
            "passwordHash",       // one-way code, should never leave the database
            "enabled",            // always true for an owner who can log in and download
            "disabledAt",         // always empty for an owner who can log in and download
            "mustChangePassword"); // a login step, not data about the owner

    @Autowired MockMvc mvc;
    @Autowired AppUserRepository users;
    @Autowired PetRepository pets;
    @Autowired EntityManager em;

    private final ObjectMapper json = new ObjectMapper();

    @BeforeEach
    void setUp() {
        AppUser anna = users.save(new AppUser("anna@test.se", "{noop}anna-secret-hash", Role.OWNER));
        AppUser bertil = users.save(new AppUser("bertil@test.se", "{noop}secret-password", Role.OWNER));

        // Anna has filled in every field there is
        Pet bella = new Pet("BELLA234");
        bella.setOwner(anna);
        bella.setPetName("Bella");
        bella.setSpecies(Species.OTHER);
        bella.setSpeciesOther("Marsvin");
        bella.setBreed("Abessinier");
        bella.setDescription("Rädd för dammsugare");
        bella.setBackground(PictureBackground.PLUM);
        bella.setContactName("Anna Andersson");
        bella.setContactPhone("070-123 45 67");
        bella.setShowContactName(false);
        bella.setContactAddress("Storgatan 1, Lund");
        bella.setShowContactAddress(true);
        bella.setSecondContactName("Kalle Karlsson");
        bella.setSecondContactPhone("070-222 33 44");
        pets.save(bella);

        // A second pet: every pet the owner has must be in the file
        Pet morris = new Pet("MORRIS23");
        morris.setOwner(anna);
        morris.setPetName("Morris");
        morris.setSpecies(Species.CAT);
        morris.setContactPhone("070-123 45 67");
        pets.save(morris);

        // Someone else's pet, with details of its own
        Pet rex = new Pet("REXX2345");
        rex.setOwner(bertil);
        rex.setPetName("Rex");
        rex.setSpecies(Species.DOG);
        rex.setContactName("Bertil Berg");
        rex.setContactPhone("070-999 99 99");
        rex.setContactAddress("Lillgatan 9, Malmö");
        rex.setSecondContactName("Greta Berg");
        rex.setSecondContactPhone("070-888 88 88");
        pets.save(rex);

        // A tag nobody has activated
        pets.save(new Pet("FREE2345"));

        em.flush();
        em.createNativeQuery("update app_user set language = 'en' where email = 'anna@test.se'").executeUpdate();
        em.clear();
    }

    @Test
    @WithMockUser(username = "anna@test.se", roles = "OWNER")
    void everyDetailTheOwnerFilledInIsInTheDownload() throws Exception {
        JsonNode data = download();

        JsonNode account = data.get("account");
        assertThat(account.get("email").asText()).isEqualTo("anna@test.se");
        assertThat(account.get("role").asText()).isEqualTo("OWNER");
        assertThat(account.get("language").asText()).isEqualTo("en");
        assertThat(account.get("createdAt").isNull()).isFalse();

        JsonNode bella = tag(data, "BELLA234");
        assertThat(bella.get("petName").asText()).isEqualTo("Bella");
        assertThat(bella.get("species").asText()).isEqualTo("OTHER");
        assertThat(bella.get("speciesOther").asText()).isEqualTo("Marsvin");
        assertThat(bella.get("breed").asText()).isEqualTo("Abessinier");
        assertThat(bella.get("description").asText()).isEqualTo("Rädd för dammsugare");
        assertThat(bella.get("background").asText()).isEqualTo("PLUM");
        assertThat(bella.get("contactName").asText()).isEqualTo("Anna Andersson");
        assertThat(bella.get("showContactName").asBoolean()).isFalse();
        assertThat(bella.get("contactPhone").asText()).isEqualTo("070-123 45 67");
        assertThat(bella.get("contactAddress").asText()).isEqualTo("Storgatan 1, Lund");
        assertThat(bella.get("showContactAddress").asBoolean()).isTrue();
        assertThat(bella.get("secondContactName").asText()).isEqualTo("Kalle Karlsson");
        assertThat(bella.get("secondContactPhone").asText()).isEqualTo("070-222 33 44");
        assertThat(bella.get("status").asText()).isEqualTo("ACTIVE");
    }

    @Test
    @WithMockUser(username = "anna@test.se", roles = "OWNER")
    void everyPetTheOwnerHasIsInTheDownloadAndNoOneElses() throws Exception {
        JsonNode data = download();

        Set<String> codes = new HashSet<>();
        data.get("tags").forEach(t -> codes.add(t.get("code").asText()));
        assertThat(codes).containsExactlyInAnyOrder("BELLA234", "MORRIS23");

        String text = data.toString();
        assertThat(text).doesNotContain(
                "REXX2345", "Rex", "bertil@test.se", "Bertil Berg", "070-999 99 99",
                "Lillgatan", "Greta Berg", "070-888 88 88", "FREE2345");
    }

    @Test
    @WithMockUser(username = "bertil@test.se", roles = "OWNER")
    void theOtherOwnerGetsOnlyTheirOwnDetails() throws Exception {
        JsonNode data = download();

        assertThat(data.get("account").get("email").asText()).isEqualTo("bertil@test.se");
        assertThat(data.get("tags")).hasSize(1);
        assertThat(tag(data, "REXX2345").get("contactAddress").asText()).isEqualTo("Lillgatan 9, Malmö");
        assertThat(data.toString()).doesNotContain(
                "anna@test.se", "Bella", "Morris", "Storgatan", "Kalle Karlsson", "070-123 45 67");
    }

    @Test
    @WithMockUser(username = "anna@test.se", roles = "OWNER")
    void newPetColumnsMustBeAddedToTheDownloadOrListedAsLeftOut() throws Exception {
        Set<String> inFile = fieldNames(tag(download(), "BELLA234"));

        for (String column : columns(Pet.class)) {
            if (PET_LEFT_OUT.contains(column)) {
                assertThat(inFile).as("%s is listed as left out but is in the file", column).doesNotContain(column);
            } else {
                assertThat(inFile)
                        .as("Pet.%s is stored but not in \"Download my data\". Add it to "
                                + "DataExportService, or to PET_LEFT_OUT here with the reason.", column)
                        .contains(column);
            }
        }
    }

    @Test
    @WithMockUser(username = "anna@test.se", roles = "OWNER")
    void newAccountColumnsMustBeAddedToTheDownloadOrListedAsLeftOut() throws Exception {
        Set<String> inFile = fieldNames(download().get("account"));

        for (String column : columns(AppUser.class)) {
            if (ACCOUNT_LEFT_OUT.contains(column)) {
                assertThat(inFile).as("%s is listed as left out but is in the file", column).doesNotContain(column);
            } else {
                assertThat(inFile)
                        .as("AppUser.%s is stored but not in \"Download my data\". Add it to "
                                + "DataExportService, or to ACCOUNT_LEFT_OUT here with the reason.", column)
                        .contains(column);
            }
        }
    }

    // ---------- helpers ----------

    private JsonNode download() throws Exception {
        byte[] zip = mvc.perform(get("/my/data"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip))) {
            ZipEntry entry;
            while ((entry = in.getNextEntry()) != null) {
                if (entry.getName().equals("petly-id-data.json")) {
                    return json.readTree(new String(in.readAllBytes(), StandardCharsets.UTF_8));
                }
            }
        }
        throw new IOException("petly-id-data.json is missing from the download");
    }

    private static JsonNode tag(JsonNode data, String code) {
        for (JsonNode t : data.get("tags")) {
            if (t.get("code").asText().equals(code)) {
                return t;
            }
        }
        throw new AssertionError(code + " is not in the download");
    }

    private static Set<String> fieldNames(JsonNode node) {
        Set<String> names = new HashSet<>();
        Iterator<String> it = node.fieldNames();
        it.forEachRemaining(names::add);
        return names;
    }

    /** Every column the database stores for this entity, by its Java name. */
    private Set<String> columns(Class<?> entity) {
        return em.getMetamodel().entity(entity).getAttributes().stream()
                .map(Attribute::getName)
                .collect(Collectors.toSet());
    }
}
