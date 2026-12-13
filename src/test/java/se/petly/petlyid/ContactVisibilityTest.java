package se.petly.petlyid;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import se.petly.petlyid.pet.Pet;
import se.petly.petlyid.pet.PetRepository;
import se.petly.petlyid.user.AppUser;
import se.petly.petlyid.user.AppUserRepository;
import se.petly.petlyid.user.Role;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * There are no "Visa på djurets sida" switches (Febo): every contact detail the owner fills in
 * is shown on the live tag page and in the static archive (fully public on GitHub Pages).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ContactVisibilityTest {

    private static final String NAME = "Anna Andersson";
    private static final String PHONE = "0701234567";
    private static final String ADDRESS = "Storgatan 1";

    @Autowired MockMvc mvc;
    @Autowired AppUserRepository users;
    @Autowired PetRepository pets;
    @Autowired EntityManager em;
    @Autowired JdbcTemplate jdbc;

    AppUser anna;

    @BeforeEach
    void setUp() {
        anna = users.save(new AppUser("anna-account@test.se", "{noop}secret-password", Role.OWNER));
        users.save(new AppUser("admin@test.se", "{noop}secret-password", Role.ADMIN));
        Pet bella = new Pet("BELLA234");
        bella.setPetName("Bella");
        bella.setContactName(NAME);
        bella.setContactPhone(PHONE);
        bella.setContactAddress(ADDRESS);
        bella.setOwner(anna);
        pets.save(bella);
        commit();
    }

    private void commit() {
        em.flush();
        em.clear();
    }

    @Test
    void everythingFilledInIsOnTheLivePage() throws Exception {
        mvc.perform(get("/t/BELLA234"))
                .andExpect(content().string(containsString(NAME)))
                .andExpect(content().string(containsString("tel:" + PHONE)))
                .andExpect(content().string(containsString(ADDRESS)));
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void everythingFilledInIsInTheArchive() throws Exception {
        String page = archivePage("t/BELLA234/index.html");
        assertThat(page).contains(NAME, PHONE, ADDRESS);
    }

    @Test
    void theShowColumnsAreGone() {
        assertThat(jdbc.queryForObject("select count(*) from information_schema.columns "
                + "where table_name = 'pet' and column_name like 'show_contact_%'", Integer.class))
                .isZero();
    }

    // ---------- no email on pets (V19) ----------

    @Test
    @WithMockUser(username = "anna-account@test.se", roles = "OWNER")
    void petsHaveNoEmailAnyMore() throws Exception {
        assertThat(jdbc.queryForObject("select count(*) from information_schema.columns "
                + "where table_name = 'pet' and column_name = 'contact_email'", Integer.class))
                .isZero();
        mvc.perform(get("/pets/BELLA234/edit"))
                .andExpect(content().string(not(containsString("contactEmail"))))
                .andExpect(content().string(not(containsString("type=\"email\""))));
        mvc.perform(get("/t/BELLA234")).andExpect(content().string(not(containsString("mailto:"))));
    }

    // ---------- the edit form ----------

    @Test
    @WithMockUser(username = "anna-account@test.se", roles = "OWNER")
    void editPageHasNoShowSwitches() throws Exception {
        mvc.perform(get("/pets/BELLA234/edit"))
                .andExpect(content().string(not(containsString("showContact"))))
                .andExpect(content().string(not(containsString("Visa på djurets sida"))))
                .andExpect(content().string(not(containsString("type=\"checkbox\""))));
    }

    @Test
    @WithMockUser(username = "anna-account@test.se", roles = "OWNER")
    void savedDetailsAreShownOnTheTagPage() throws Exception {
        mvc.perform(post("/pets/BELLA234/edit").with(csrf())
                        .param("version", "0").param("petName", "Bella")
                        .param("contactName", "Erik").param("contactPhone", "0709999999")
                        .param("contactAddress", "Lillgatan 2").param("contactPostcode", "21122").param("contactCity", "Malmö"))
                .andExpect(status().is3xxRedirection());
        commit();
        mvc.perform(get("/t/BELLA234"))
                .andExpect(content().string(containsString("Erik")))
                .andExpect(content().string(containsString("0709999999")))
                .andExpect(content().string(containsString("Lillgatan 2")))
                .andExpect(content().string(containsString("211 22 Malmö")));
    }

    // ---------- helpers ----------

    private String archivePage(String path) throws Exception {
        byte[] bytes = mvc.perform(get("/admin/archive.zip"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes), StandardCharsets.UTF_8)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (entry.getName().equals(path)) {
                    return new String(zip.readAllBytes(), StandardCharsets.UTF_8);
                }
            }
        }
        throw new AssertionError(path + " not in archive");
    }
}
