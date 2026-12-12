package se.petly.petlyid.feedback;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;

/**
 * The contact form: visitors send feedback, admins read it on /admin/feedback.
 * Nothing is emailed, so Petly ID's own address never has to be shown.
 *
 * Spam protection:
 *   - at most {@value #MAX_PER_SENDER} messages per sender (IP address) per hour,
 *   - at most {@value #MAX_PER_HOUR} messages in total per hour, so a bot with many
 *     addresses can't fill the database,
 *   - a hidden "website" field (honeypot) in the form, checked in ContactController.
 * The IP address itself is never stored, only a SHA-256 hash of it, cleared after a day.
 */
@Service
public class FeedbackService {

    static final int MAX_PER_SENDER = 3;
    static final int MAX_PER_HOUR = 30;
    static final Duration WINDOW = Duration.ofHours(1);

    public enum Result { SENT, TOO_MANY }

    private final FeedbackRepository feedback;

    public FeedbackService(FeedbackRepository feedback) {
        this.feedback = feedback;
    }

    /** Saves a message, unless this sender (or everyone together) has sent too many lately. */
    public Result send(String message, String replyEmail, String senderIp) {
        Instant now = Instant.now();
        Instant windowStart = now.minus(WINDOW);
        String sender = hash(senderIp);
        if (feedback.countBySenderHashAndCreatedAtAfter(sender, windowStart) >= MAX_PER_SENDER
                || feedback.countByCreatedAtAfter(windowStart) >= MAX_PER_HOUR) {
            return Result.TOO_MANY;
        }
        String email = replyEmail == null || replyEmail.isBlank() ? null : replyEmail.trim().toLowerCase(Locale.ROOT);
        feedback.save(new Feedback(message.trim(), email, sender, now));
        return Result.SENT;
    }

    public List<Feedback> all() {
        return feedback.findAllByOrderByCreatedAtDesc();
    }

    public long unreadCount() {
        return feedback.countByReadAtIsNull();
    }

    @Transactional
    public void setRead(long id, boolean read) {
        feedback.findById(id).ifPresent(f -> {
            if (read) {
                f.markRead(Instant.now());
            } else {
                f.markUnread();
            }
        });
    }

    @Transactional
    public void delete(long id) {
        feedback.findById(id).ifPresent(feedback::delete);
    }

    static String hash(String ip) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(String.valueOf(ip).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e); // every Java has SHA-256
        }
    }
}
