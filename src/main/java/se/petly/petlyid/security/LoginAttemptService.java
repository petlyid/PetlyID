package se.petly.petlyid.security;

import org.springframework.context.event.EventListener;
import org.springframework.security.authentication.event.AuthenticationSuccessEvent;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;

/**
 * Login rate limiting, two limits within 15 minutes:
 *   - at most 5 attempts for one email from one visitor address (see ClientIp),
 *   - at most 20 attempts from one visitor address, whatever emails it tries.
 * Further attempts are refused, with the same "wrong email or password" as a wrong password,
 * until older attempts are more than 15 minutes old. A successful login starts over for that
 * email from that address.
 *
 * The email limit counts per address on purpose: if it counted per email alone, a stranger
 * who knows an owner's email could keep that owner locked out for good just by failing
 * five times every 15 minutes. Now the stranger only locks themselves out.
 *
 * Counted in the database, so it holds with several app instances. The attempt is saved
 * (and committed) BEFORE it is counted: when many attempts arrive at once, each one
 * counts at least every attempt saved before it, so no more than the limit can get through.
 * That's why the methods below are deliberately not @Transactional.
 *
 * Attempts for emails that have no account are counted the same way, so the behaviour
 * never reveals whether an account exists.
 */
@Service
public class LoginAttemptService {

    static final int MAX_ATTEMPTS = 5;
    static final int MAX_ATTEMPTS_PER_IP = 20;
    static final Duration WINDOW = Duration.ofMinutes(15);

    private final LoginAttemptRepository attempts;

    public LoginAttemptService(LoginAttemptRepository attempts) {
        this.attempts = attempts;
    }

    static String normalize(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    /** Records an attempt for this email from this address; returns false if it is over a limit and must be refused. */
    public boolean tryAttempt(String email, String ip) {
        String key = normalize(email);
        Instant now = Instant.now();
        Instant windowStart = now.minus(WINDOW);
        attempts.deleteOlderThan(windowStart); // housekeeping, keeps the table small
        attempts.saveAndFlush(new LoginAttempt(key, ip, now));
        return attempts.countByEmailAndIpAndAttemptedAtAfter(key, ip, windowStart) <= MAX_ATTEMPTS
                && attempts.countByIpAndAttemptedAtAfter(ip, windowStart) <= MAX_ATTEMPTS_PER_IP;
    }

    /** Clears the count for this email from every address, e.g. when an admin has reset the password. */
    public void clear(String email) {
        attempts.deleteByEmail(normalize(email));
    }

    /**
     * A successful login clears the count for that email from that address only, so it
     * doesn't wipe a stranger's failed attempts (which also count toward the stranger's
     * own per-address limit).
     */
    @EventListener
    public void onSuccess(AuthenticationSuccessEvent event) {
        String email = normalize(event.getAuthentication().getName());
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes request) {
            attempts.deleteByEmailAndIp(email, ClientIp.of(request.getRequest()));
        } else {
            attempts.deleteByEmail(email);
        }
    }
}
