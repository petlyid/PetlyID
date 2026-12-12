package se.petly.petlyid.feedback;

import jakarta.persistence.*;

import java.time.Instant;

/** One message sent with the contact form (see FeedbackService). */
@Entity
@Table(name = "feedback")
public class Feedback {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String message;

    /** Where to answer, if the sender wants an answer. null otherwise. */
    private String replyEmail;

    @Column(nullable = false)
    private Instant createdAt;

    /** When an admin marked it as read. null = unread. */
    private Instant readAt;

    /** Hash of the sender's IP address, for the rate limit only. Cleared after a day. */
    private String senderHash;

    protected Feedback() {
        // for JPA
    }

    public Feedback(String message, String replyEmail, String senderHash, Instant createdAt) {
        this.message = message;
        this.replyEmail = replyEmail;
        this.senderHash = senderHash;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public String getMessage() { return message; }
    public String getReplyEmail() { return replyEmail; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getReadAt() { return readAt; }
    public boolean isUnread() { return readAt == null; }

    void markRead(Instant when) { this.readAt = when; }
    void markUnread() { this.readAt = null; }
}
