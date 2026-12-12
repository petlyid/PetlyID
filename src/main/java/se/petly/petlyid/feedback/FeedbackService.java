package se.petly.petlyid.feedback;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import se.petly.petlyid.web.SenderHash;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;

/**
 * The contact form: visitors send feedback, admins read it on /admin/feedback.
 * Nothing is emailed, so Petly ID's own address never has to be shown.
 *
 * Spam protection:
 *   - at most {@value #MAX_PER_SENDER} messages per sender (IP address) per hour,
 *   - a hidden "website" field (honeypot) in the form, checked in ContactController.
 * There is no limit for everyone together: one bot could then block the form for every visitor.
 * The IP address itself is never stored, only a keyed hash of it (SenderHash), cleared after a day.
 */
@Service
public class FeedbackService {

    static final int MAX_PER_SENDER = 3;
    static final Duration WINDOW = Duration.ofHours(1);

    public enum Result { SENT, TOO_MANY }

    private final FeedbackRepository feedback;
    private final SenderHash senderHash;

    public FeedbackService(FeedbackRepository feedback, SenderHash senderHash) {
        this.feedback = feedback;
        this.senderHash = senderHash;
    }

    /** Saves a message, unless this sender has sent too many lately. */
    public Result send(String message, String replyEmail, String senderIp) {
        Instant now = Instant.now();
        String sender = senderHash.of(senderIp);
        if (feedback.countBySenderHashAndCreatedAtAfter(sender, now.minus(WINDOW)) >= MAX_PER_SENDER) {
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
}
