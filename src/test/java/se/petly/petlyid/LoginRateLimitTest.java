package se.petly.petlyid;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import se.petly.petlyid.security.LoginAttempt;
import se.petly.petlyid.security.LoginAttemptRepository;
import se.petly.petlyid.user.AppUser;
import se.petly.petlyid.user.AppUserRepository;
import se.petly.petlyid.user.Role;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;

/**
 * At most 5 login attempts per email from one address, and 20 in total from one address,
 * within 15 minutes. After that even the right password is refused, with the same
 * "wrong email or password" and no hint. MockMvc requests come from 127.0.0.1 unless a
 * test says otherwise.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class LoginRateLimitTest {

    private static final String PASSWORD = "secret-password";

    @Autowired MockMvc mvc;
    @Autowired AppUserRepository users;
    @Autowired LoginAttemptRepository attempts;

    @BeforeEach
    void setUp() {
        users.save(new AppUser("anna@test.se", "{noop}" + PASSWORD, Role.OWNER));
        users.save(new AppUser("bob@test.se", "{noop}" + PASSWORD, Role.OWNER));
    }

    private void wrongPassword(String email, int times) throws Exception {
        for (int i = 0; i < times; i++) {
            mvc.perform(formLogin("/login").user(email).password("wrong-password"))
                    .andExpect(redirectedUrl("/login?error"))
                    .andExpect(unauthenticated());
        }
    }

    @Test
    void afterFiveFailuresEvenTheRightPasswordIsRefused() throws Exception {
        wrongPassword("anna@test.se", 5);

        mvc.perform(formLogin("/login").user("anna@test.se").password(PASSWORD))
                .andExpect(redirectedUrl("/login?error")) // same page as a wrong password
                .andExpect(unauthenticated());
    }

    @Test
    void fewerThanFiveFailuresStillLetsTheUserIn() throws Exception {
        wrongPassword("anna@test.se", 4);

        mvc.perform(formLogin("/login").user("anna@test.se").password(PASSWORD))
                .andExpect(redirectedUrl("/my/pets"))
                .andExpect(authenticated());
    }

    @Test
    void successfulLoginResetsTheCount() throws Exception {
        wrongPassword("anna@test.se", 4);
        mvc.perform(formLogin("/login").user("anna@test.se").password(PASSWORD))
                .andExpect(authenticated());

        wrongPassword("anna@test.se", 4);
        mvc.perform(formLogin("/login").user("anna@test.se").password(PASSWORD))
                .andExpect(authenticated());
    }

    @Test
    void attemptsOlderThan15MinutesDoNotCount() throws Exception {
        Instant longAgo = Instant.now().minus(Duration.ofMinutes(16));
        for (int i = 0; i < 5; i++) {
            attempts.save(new LoginAttempt("anna@test.se", "127.0.0.1", longAgo));
        }

        mvc.perform(formLogin("/login").user("anna@test.se").password(PASSWORD))
                .andExpect(authenticated());
    }

    @Test
    void limitIsPerEmail() throws Exception {
        wrongPassword("anna@test.se", 6);

        mvc.perform(formLogin("/login").user("bob@test.se").password(PASSWORD))
                .andExpect(authenticated());
    }

    @Test
    void emailCaseAndSpacesDoNotGetAroundTheLimit() throws Exception {
        wrongPassword("ANNA@test.se", 3);
        wrongPassword(" anna@TEST.se ", 2);

        mvc.perform(formLogin("/login").user("anna@test.se").password(PASSWORD))
                .andExpect(unauthenticated());
    }

    @Test
    void unknownEmailIsCountedTheSameWay() throws Exception {
        // Same response every time, so nobody can tell whether the account exists
        wrongPassword("nobody@test.se", 7);

        assertThat(attempts.countByEmailAndAttemptedAtAfter(
                "nobody@test.se", Instant.now().minus(Duration.ofMinutes(15)))).isEqualTo(7);
    }

    // --- per visitor address ---

    /** A login POST from a given address, as getRemoteAddr() sees it (no Cloudflare in front). */
    private org.springframework.test.web.servlet.ResultActions loginFrom(String ip, String email, String password)
            throws Exception {
        return mvc.perform(post("/login").param("username", email).param("password", password).with(csrf())
                .with(request -> { request.setRemoteAddr(ip); return request; }));
    }

    @Test
    void aStrangerCannotLockTheOwnerOut() throws Exception {
        // Someone who knows Anna's email keeps guessing from their own address...
        for (int i = 0; i < 10; i++) {
            loginFrom("203.0.113.7", "anna@test.se", "guess-" + i).andExpect(redirectedUrl("/login?error"));
        }
        // ...and is locked out themselves, even with the right password,
        loginFrom("203.0.113.7", "anna@test.se", PASSWORD).andExpect(unauthenticated());
        // but Anna, on her own phone, still gets in.
        loginFrom("198.51.100.20", "anna@test.se", PASSWORD)
                .andExpect(redirectedUrl("/my/pets"))
                .andExpect(authenticated());
    }

    @Test
    void oneAddressCanOnlyTryAFewEmails() throws Exception {
        // 4 guesses each at 5 different emails stays under the per-email limit, but is 20 in total
        for (int e = 0; e < 5; e++) {
            for (int i = 0; i < 4; i++) {
                loginFrom("203.0.113.7", "victim" + e + "@test.se", "guess").andExpect(unauthenticated());
            }
        }
        // the 21st attempt from that address is refused, even for an account it never tried
        loginFrom("203.0.113.7", "bob@test.se", PASSWORD).andExpect(unauthenticated());
        // other addresses are not affected
        loginFrom("198.51.100.20", "bob@test.se", PASSWORD).andExpect(authenticated());
    }

    @Test
    void aMadeUpForwardedForDoesNotGetAroundTheLimit() throws Exception {
        // Behind Render, Cloudflare sets True-Client-IP; X-Forwarded-For starts with whatever the visitor sent.
        for (int i = 0; i < 5; i++) {
            mvc.perform(post("/login").param("username", "anna@test.se").param("password", "wrong").with(csrf())
                            .header("True-Client-IP", "203.0.113.7")
                            .header("X-Forwarded-For", "10.0.0." + i + ", 203.0.113.7"))
                    .andExpect(unauthenticated());
        }
        mvc.perform(post("/login").param("username", "anna@test.se").param("password", PASSWORD).with(csrf())
                        .header("True-Client-IP", "203.0.113.7")
                        .header("X-Forwarded-For", "10.0.0.99, 203.0.113.7"))
                .andExpect(unauthenticated());
    }

    @Test
    void theOwnersSuccessDoesNotResetTheStrangersCount() throws Exception {
        for (int i = 0; i < 5; i++) {
            loginFrom("203.0.113.7", "anna@test.se", "guess").andExpect(unauthenticated());
        }
        loginFrom("198.51.100.20", "anna@test.se", PASSWORD).andExpect(authenticated());

        loginFrom("203.0.113.7", "anna@test.se", PASSWORD).andExpect(unauthenticated());
    }
}
