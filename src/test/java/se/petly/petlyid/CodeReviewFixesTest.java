package se.petly.petlyid;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;
import se.petly.petlyid.feedback.FeedbackRepository;
import se.petly.petlyid.pet.Pet;
import se.petly.petlyid.pet.PetPhoto;
import se.petly.petlyid.pet.PetPhotoRepository;
import se.petly.petlyid.pet.PetRepository;
import se.petly.petlyid.user.AppUser;
import se.petly.petlyid.user.AppUserRepository;
import se.petly.petlyid.user.Role;
import se.petly.petlyid.web.RegisterRateLimit;
import se.petly.petlyid.web.SenderHash;

import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HexFormat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Fixes from the code review: spam limits, photo caching, noindex, admin paging. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class CodeReviewFixesTest {

    @Autowired MockMvc mvc;
    @Autowired FeedbackRepository feedback;
    @Autowired AppUserRepository users;
    @Autowired PetRepository pets;
    @Autowired PetPhotoRepository photos;
    @Autowired RegisterRateLimit registerLimit;
    @Autowired SenderHash senderHash;
    @Autowired EntityManager em;

    @BeforeEach
    void setUp() {
        feedback.deleteAll();
        registerLimit.clear();
    }

    // ---------- contact form ----------

    @Test
    void manyDifferentSendersAreNotBlockedByATotalLimit() throws Exception {
        // 40 messages from 40 addresses in one hour: a bot with many addresses can't block everyone
        for (int i = 0; i < 40; i++) {
            String ip = "10.0.0." + i;
            mvc.perform(post("/contact").with(csrf()).with(r -> { r.setRemoteAddr(ip); return r; })
                            .param("message", "Hej " + i))
                    .andExpect(redirectedUrl("/contact?sent"));
        }
        assertThat(feedback.count()).isEqualTo(40);
    }

    @Test
    void senderIsStillLimitedPerAddress() throws Exception {
        for (int i = 0; i < 3; i++) {
            mvc.perform(post("/contact").with(csrf()).param("message", "Hej")).andExpect(redirectedUrl("/contact?sent"));
        }
        mvc.perform(post("/contact").with(csrf()).param("message", "Hej"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Du har skickat flera meddelanden på kort tid")));
        assertThat(feedback.count()).isEqualTo(3);
    }

    @Test
    void contactLimitUsesTheCloudflareAddress() throws Exception {
        // the connection address changes each time (as a faked X-Forwarded-For would), Cloudflare's doesn't
        for (int i = 0; i < 3; i++) {
            String ip = "10.1.1." + i;
            mvc.perform(post("/contact").with(csrf()).header("True-Client-IP", "203.0.113.8")
                            .with(r -> { r.setRemoteAddr(ip); return r; }).param("message", "Hej"))
                    .andExpect(redirectedUrl("/contact?sent"));
        }
        mvc.perform(post("/contact").with(csrf()).header("True-Client-IP", "203.0.113.8")
                        .with(r -> { r.setRemoteAddr("10.1.1.99"); return r; }).param("message", "Hej"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Du har skickat flera meddelanden på kort tid")));
    }

    @Test
    void storedSenderIsAKeyedHashNotAPlainSha256OfTheAddress() throws Exception {
        mvc.perform(post("/contact").with(csrf()).with(r -> { r.setRemoteAddr("192.0.2.7"); return r; })
                .param("message", "Hej")).andExpect(redirectedUrl("/contact?sent"));
        String plainSha256 = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest("192.0.2.7".getBytes(StandardCharsets.UTF_8)));
        Instant longAgo = Instant.EPOCH;
        assertThat(feedback.countBySenderHashAndCreatedAtAfter(plainSha256, longAgo)).isZero();
        assertThat(feedback.countBySenderHashAndCreatedAtAfter("192.0.2.7", longAgo)).isZero();
        // the same address counts as the same sender
        assertThat(feedback.countBySenderHashAndCreatedAtAfter(senderHash.of("192.0.2.7"), longAgo)).isEqualTo(1);
    }

    @Test
    void differentKeysGiveDifferentHashes() {
        assertThat(new SenderHash("key-one").of("192.0.2.7")).isNotEqualTo(new SenderHash("key-two").of("192.0.2.7"));
        assertThat(new SenderHash("key-one").of("192.0.2.7")).isEqualTo(new SenderHash("key-one").of("192.0.2.7"));
    }

    // ---------- registration ----------

    @Test
    void registerHoneypotMakesNoAccount() throws Exception {
        mvc.perform(get("/register")).andExpect(content().string(containsString("name=\"website\"")));
        mvc.perform(post("/register").with(csrf())
                        .param("email", "bot@test.se").param("password", "secret-password")
                        .param("confirmPassword", "secret-password").param("website", "http://spam.example"))
                .andExpect(redirectedUrl("/login"));
        assertThat(users.existsByEmailIgnoreCase("bot@test.se")).isFalse();
    }

    @Test
    void registerIsLimitedPerAddress() throws Exception {
        for (int i = 0; i < 20; i++) {
            // a taken email: refused with a message, but each try still counts
            mvc.perform(post("/register").with(csrf()).with(r -> { r.setRemoteAddr("198.51.100.9"); return r; })
                            .param("email", "x" + i).param("password", "short"))
                    .andExpect(status().isOk());
        }
        mvc.perform(post("/register").with(csrf()).with(r -> { r.setRemoteAddr("198.51.100.9"); return r; })
                        .param("email", "real@test.se").param("password", "secret-password")
                        .param("confirmPassword", "secret-password"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Du har gjort för många försök på kort tid")));
        assertThat(users.existsByEmailIgnoreCase("real@test.se")).isFalse();

        // a made-up X-Forwarded-For can't dodge the limit when Cloudflare says who it is
        mvc.perform(post("/register").with(csrf()).header("True-Client-IP", "203.0.113.5")
                .with(r -> { r.setRemoteAddr("10.9.9.9"); return r; })
                .param("email", "y").param("password", "short")).andExpect(status().isOk());

        // another address is not affected
        mvc.perform(post("/register").with(csrf()).with(r -> { r.setRemoteAddr("198.51.100.10"); return r; })
                        .param("email", "real@test.se").param("password", "secret-password")
                        .param("confirmPassword", "secret-password"))
                .andExpect(redirectedUrl("/my/pets"));
    }

    // ---------- the photo ----------

    private void bellaWithPhoto() {
        AppUser anna = users.save(new AppUser("anna@test.se", "{noop}secret-password", Role.OWNER));
        Pet bella = new Pet("BELLA234");
        bella.setOwner(anna);
        bella.setPetName("Bella");
        pets.save(bella);
        PetPhoto photo = new PetPhoto("BELLA234");
        photo.replace(new byte[] {1, 2, 3});
        photos.save(photo);
        em.flush();
    }

    @Test
    void photoMustBeCheckedAgainEveryTimeAndHasAnEtag() throws Exception {
        bellaWithPhoto();
        MvcResult first = mvc.perform(get("/t/BELLA234/photo.jpg"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-cache"))
                .andReturn();
        String etag = first.getResponse().getHeader("ETag");
        assertThat(etag).isNotBlank();

        mvc.perform(get("/t/BELLA234/photo.jpg").header("If-None-Match", etag))
                .andExpect(status().isNotModified());

        // removed: the next check finds nothing, so no old copy is shown
        photos.deleteById("BELLA234");
        em.flush();
        mvc.perform(get("/t/BELLA234/photo.jpg").header("If-None-Match", etag))
                .andExpect(status().isNotFound());
    }

    // ---------- search engines ----------

    @Test
    void tagPagesSayNoindexButOtherPagesDoNot() throws Exception {
        bellaWithPhoto();
        pets.save(new Pet("FREE2345"));
        em.flush();
        mvc.perform(get("/t/BELLA234")).andExpect(content().string(containsString("<meta name=\"robots\" content=\"noindex\">")));
        mvc.perform(get("/t/FREE2345")).andExpect(content().string(containsString("<meta name=\"robots\" content=\"noindex\">")));
        mvc.perform(get("/")).andExpect(content().string(not(containsString("noindex"))));
        mvc.perform(get("/robots.txt")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Disallow: /t/")));
    }

    // ---------- admin page ----------

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void adminTagListIsPaged() throws Exception {
        users.save(new AppUser("admin@test.se", "{noop}secret-password", Role.ADMIN));
        for (int i = 0; i < 25; i++) {
            pets.save(new Pet(String.format("PAGE%04d", i)));
        }
        em.flush();

        // 10 tags per page
        mvc.perform(get("/admin").param("show", "unlinked"))
                .andExpect(content().string(allOf(
                        containsString(">PAGE0000<"), containsString(">PAGE0009<"),
                        not(containsString(">PAGE0010<")),
                        containsString("Sida 1 av 3"),
                        containsString("href=\"/admin?show=unlinked&amp;page=2\""),
                        containsString("for=\"tag-count\""))));

        mvc.perform(get("/admin").param("show", "unlinked").param("page", "2"))
                .andExpect(content().string(allOf(
                        not(containsString(">PAGE0009<")), containsString(">PAGE0010<"), containsString(">PAGE0019<"),
                        not(containsString(">PAGE0020<")),
                        containsString("Sida 2 av 3"),
                        containsString("href=\"/admin?show=unlinked\""),
                        containsString("href=\"/admin?show=unlinked&amp;page=3\""))));

        // a page past the end shows the last page instead of an empty list
        mvc.perform(get("/admin").param("show", "unlinked").param("page", "99"))
                .andExpect(content().string(allOf(containsString(">PAGE0024<"), containsString("Sida 3 av 3"))));
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void adminCanSearchByPetNameOwnerEmailOrCode() throws Exception {
        users.save(new AppUser("admin@test.se", "{noop}secret-password", Role.ADMIN));
        AppUser anna = users.save(new AppUser("anna.svensson@test.se", "{noop}secret-password", Role.OWNER));
        AppUser erik = users.save(new AppUser("erik@test.se", "{noop}secret-password", Role.OWNER));
        Pet bella = new Pet("BELLA234");
        bella.setOwner(anna);
        bella.setPetName("Bella");
        pets.save(bella);
        Pet sigge = new Pet("SIGGE234");
        sigge.setOwner(erik);
        sigge.setPetName("Sigge 100%");
        pets.save(sigge);
        pets.save(new Pet("FREE2345"));
        em.flush();

        // pet name, any part, ignoring case
        mvc.perform(get("/admin").param("q", "BEL"))
                .andExpect(content().string(allOf(containsString(">BELLA234<"),
                        not(containsString(">SIGGE234<")), not(containsString(">FREE2345<")))));
        // owner email
        mvc.perform(get("/admin").param("q", "svensson"))
                .andExpect(content().string(allOf(containsString(">BELLA234<"), not(containsString(">SIGGE234<")))));
        // tag code
        mvc.perform(get("/admin").param("q", "free"))
                .andExpect(content().string(allOf(containsString(">FREE2345<"), not(containsString(">BELLA234<")))));
        // % is matched as itself, not as "anything"
        mvc.perform(get("/admin").param("q", "%"))
                .andExpect(content().string(allOf(containsString(">SIGGE234<"), not(containsString(">BELLA234<")))));
        // the filter keeps the search, and its numbers count only the matches
        mvc.perform(get("/admin").param("q", "e"))
                .andExpect(content().string(allOf(
                        containsString("href=\"/admin?show=linked&amp;q=e\""),
                        containsString("value=\"e\""))));
        mvc.perform(get("/admin").param("q", "nobody"))
                .andExpect(content().string(containsString("Inga brickor matchar sökningen.")));
        // without a search the links stay plain
        mvc.perform(get("/admin"))
                .andExpect(content().string(containsString("href=\"/admin?show=linked\"")));
    }
}
