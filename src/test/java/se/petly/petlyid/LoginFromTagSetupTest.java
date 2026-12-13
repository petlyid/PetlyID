package se.petly.petlyid;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import se.petly.petlyid.pet.Pet;
import se.petly.petlyid.pet.PetRepository;
import se.petly.petlyid.user.AppUser;
import se.petly.petlyid.user.AppUserRepository;
import se.petly.petlyid.user.Role;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * "Log in" on a scanned new tag's "Create an account" page: after logging in, the owner goes
 * on to activating that tag, even if the browser fetched something else in the background
 * while the login page was open (Safari asks for /apple-touch-icon.png). Before the fix that
 * address replaced the tag, and the owner landed on "Not allowed" after logging in.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class LoginFromTagSetupTest {

    @Autowired MockMvc mvc;
    @Autowired AppUserRepository users;
    @Autowired PetRepository pets;

    @Test
    void loggingInFromTheSetupPageGoesOnToActivatingTheTag() throws Exception {
        users.save(new AppUser("owner@test.se", "{noop}secret-password", Role.OWNER));
        pets.save(new Pet("FREE2345"));
        MockHttpSession session = new MockHttpSession();

        mvc.perform(get("/t/FREE2345/setup").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/my/claim/FREE2345\"")));
        mvc.perform(get("/my/claim/FREE2345").session(session))
                .andExpect(redirectedUrl("http://localhost/login"));
        mvc.perform(get("/login").session(session))
                .andExpect(content().string(containsString("Logga in för att aktivera din nya bricka.")));

        // the browser's own background requests while the login page is open
        mvc.perform(get("/apple-touch-icon.png").session(session).accept("image/png"));
        mvc.perform(get("/apple-touch-icon-precomposed.png").session(session).accept("image/png"));

        mvc.perform(post("/login").session(session).with(csrf())
                        .param("username", "owner@test.se").param("password", "secret-password"))
                .andExpect(redirectedUrl("http://localhost/my/claim/FREE2345?continue"));
        mvc.perform(get("/my/claim/FREE2345").param("continue", "").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Vad heter ditt djur?")));
    }

    @Test
    void anAddressThatIsNotAPageIsNeverWhereLoginGoes() throws Exception {
        users.save(new AppUser("owner@test.se", "{noop}secret-password", Role.OWNER));
        MockHttpSession session = new MockHttpSession();

        mvc.perform(get("/apple-touch-icon.png").session(session).accept("image/png"));
        mvc.perform(post("/login").session(session).with(csrf())
                        .param("username", "owner@test.se").param("password", "secret-password"))
                .andExpect(redirectedUrl("/my/pets"));
    }
}
