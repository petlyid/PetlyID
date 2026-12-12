package se.petly.petlyid;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import se.petly.petlyid.feedback.Feedback;
import se.petly.petlyid.feedback.FeedbackRepository;
import se.petly.petlyid.user.AppUser;
import se.petly.petlyid.user.AppUserRepository;
import se.petly.petlyid.user.Role;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The contact form saves feedback for admins, with spam protection. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class FeedbackTest {

    @Autowired MockMvc mvc;
    @Autowired FeedbackRepository feedback;
    @Autowired AppUserRepository users;

    @BeforeEach
    void empty() {
        feedback.deleteAll();
    }

    @Test
    void visitorCanSendFeedback() throws Exception {
        mvc.perform(get("/contact")).andExpect(status().isOk());
        mvc.perform(post("/contact").with(csrf())
                        .param("message", "  Fin sida!  ").param("email", "Anna@Example.se"))
                .andExpect(redirectedUrl("/contact?sent"));
        assertThat(feedback.findAll()).singleElement().satisfies(f -> {
            assertThat(f.getMessage()).isEqualTo("Fin sida!");
            assertThat(f.getReplyEmail()).isEqualTo("anna@example.se");
            assertThat(f.isUnread()).isTrue();
        });
    }

    @Test
    void emailIsOptional() throws Exception {
        mvc.perform(post("/contact").with(csrf()).param("message", "Hej").param("email", ""))
                .andExpect(redirectedUrl("/contact?sent"));
        assertThat(feedback.findAll()).singleElement()
                .satisfies(f -> assertThat(f.getReplyEmail()).isNull());
    }

    @Test
    void emptyMessageIsRefused() throws Exception {
        mvc.perform(post("/contact").with(csrf()).param("message", "   "))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Skriv ett meddelande")));
        assertThat(feedback.count()).isZero();
    }

    @Test
    void tooLongMessageIsRefused() throws Exception {
        mvc.perform(post("/contact").with(csrf()).param("message", "a".repeat(2001)))
                .andExpect(status().isOk());
        assertThat(feedback.count()).isZero();
    }

    @Test
    void honeypotPretendsToSendButSavesNothing() throws Exception {
        mvc.perform(post("/contact").with(csrf()).param("message", "Buy now").param("website", "http://spam.example"))
                .andExpect(redirectedUrl("/contact?sent"));
        assertThat(feedback.count()).isZero();
    }

    @Test
    void oneSenderCanSendThreeMessagesAnHour() throws Exception {
        for (int i = 0; i < 3; i++) {
            mvc.perform(post("/contact").with(csrf()).param("message", "Meddelande " + i))
                    .andExpect(redirectedUrl("/contact?sent"));
        }
        mvc.perform(post("/contact").with(csrf()).param("message", "En till"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("flera meddelanden på kort tid")));
        assertThat(feedback.count()).isEqualTo(3);
        // someone else can still send
        mvc.perform(post("/contact").with(csrf()).param("message", "Från någon annan")
                        .with(r -> { r.setRemoteAddr("203.0.113.9"); return r; }))
                .andExpect(redirectedUrl("/contact?sent"));
    }

    @Test
    void visitorsCannotOpenTheInbox() throws Exception {
        mvc.perform(get("/admin/feedback"))
                .andExpect(status().is3xxRedirection()); // not logged in: to the login page
    }

    @Test
    @WithMockUser(roles = "OWNER")
    void ownerIsRefused() throws Exception {
        mvc.perform(get("/admin/feedback")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void adminReadsMarksAndDeletes() throws Exception {
        users.save(new AppUser("admin@test.se", "{noop}secret-password", Role.ADMIN));
        mvc.perform(post("/contact").with(csrf()).param("message", "Kan ni lägga till kaniner?").param("email", "a@b.se"));
        Feedback f = feedback.findAll().getFirst();

        mvc.perform(get("/admin")).andExpect(content().string(containsString("1 oläst meddelande")));
        mvc.perform(get("/admin/feedback"))
                .andExpect(content().string(containsString("Kan ni lägga till kaniner?")))
                .andExpect(content().string(containsString("mailto:a@b.se")));

        mvc.perform(post("/admin/feedback/{id}/read", f.getId()).with(csrf()).param("read", "true"))
                .andExpect(redirectedUrl("/admin/feedback"));
        assertThat(feedback.findById(f.getId())).get().satisfies(x -> assertThat(x.isUnread()).isFalse());

        mvc.perform(post("/admin/feedback/{id}/delete", f.getId()).with(csrf()))
                .andExpect(redirectedUrl("/admin/feedback"));
        assertThat(feedback.count()).isZero();
    }
}
