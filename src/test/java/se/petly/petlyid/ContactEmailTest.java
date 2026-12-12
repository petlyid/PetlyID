package se.petly.petlyid;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import se.petly.petlyid.user.AppUser;
import se.petly.petlyid.user.AppUserRepository;
import se.petly.petlyid.user.Role;

import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;

/**
 * The footer on the home page, the sign-in page and My pets links to the contact form,
 * and Petly ID's email address is not shown there. The privacy page still gives it (GDPR).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ContactEmailTest {

    private static final String ADDRESS = "petly.id.uf@outlook.com";
    private static final String FORM_LINK = "href=\"/contact\"";

    @Autowired MockMvc mvc;
    @Autowired AppUserRepository users;

    @Test
    void publicPagesLinkToTheContactFormWithoutTheAddress() throws Exception {
        for (String page : new String[] {"/", "/login"}) {
            mvc.perform(get(page)).andExpect(content().string(allOf(
                    containsString("class=\"site-footer\""),
                    containsString("Kontakta oss"),
                    containsString(FORM_LINK),
                    not(containsString(ADDRESS)))));
        }
    }

    @Test
    void englishSaysContactUs() throws Exception {
        mvc.perform(get("/").param("lang", "en"))
                .andExpect(content().string(allOf(containsString("Contact us"), containsString(FORM_LINK))));
    }

    @Test
    @WithMockUser(username = "owner@test.se", roles = "OWNER")
    void loggedInPagesLinkToTheContactForm() throws Exception {
        users.save(new AppUser("owner@test.se", "{noop}secret-password", Role.OWNER));
        mvc.perform(get("/my/pets"))
                .andExpect(content().string(allOf(containsString(FORM_LINK), not(containsString(ADDRESS)))));
    }

    @Test
    void contactPageDoesNotShowTheAddress() throws Exception {
        mvc.perform(get("/contact")).andExpect(content().string(not(containsString(ADDRESS))));
    }

    @Test
    void privacyPageStillGivesTheAddress() throws Exception {
        mvc.perform(get("/privacy"))
                .andExpect(content().string(containsString("href=\"mailto:" + ADDRESS + "\"")));
    }

    @Test
    void otherPagesLeaveTheFooterOut() throws Exception {
        for (String page : new String[] {"/register", "/privacy"}) {
            mvc.perform(get(page)).andExpect(content().string(not(containsString("class=\"site-footer\""))));
        }
    }
}
