package se.petly.petlyid.web;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Limits how often one IP address can send the registration form: at most
 * {@value #MAX_PER_SENDER} tries per hour. Stops a bot from creating accounts in bulk or
 * trying thousands of emails to see which are registered.
 *
 * Kept in memory only (nothing in the database), keyed by the IP's keyed hash (SenderHash),
 * and forgotten after an hour or when the app restarts.
 */
@Component
public class RegisterRateLimit {

    static final int MAX_PER_SENDER = 20;
    static final Duration WINDOW = Duration.ofHours(1);
    /** Above this many senders, old ones are swept out, so memory can't grow without end. */
    private static final int SWEEP_ABOVE = 10_000;

    private final Map<String, Deque<Instant>> attempts = new ConcurrentHashMap<>();
    private final SenderHash senderHash;
    private final Clock clock;

    @Autowired
    public RegisterRateLimit(SenderHash senderHash) {
        this(senderHash, Clock.systemUTC());
    }

    RegisterRateLimit(SenderHash senderHash, Clock clock) {
        this.senderHash = senderHash;
        this.clock = clock;
    }

    /** Counts a try from this IP. False if it has already tried too often in the last hour. */
    public boolean tryAttempt(String ip) {
        Instant now = clock.instant();
        Instant windowStart = now.minus(WINDOW);
        if (attempts.size() > SWEEP_ABOVE) {
            // forget senders with no tries in the last hour (compute* runs atomically per sender)
            for (String sender : attempts.keySet()) {
                attempts.computeIfPresent(sender, (k, times) -> dropOld(times, windowStart).isEmpty() ? null : times);
            }
        }
        boolean[] allowed = {false};
        attempts.compute(senderHash.of(ip), (k, times) -> {
            Deque<Instant> recent = times == null ? new ArrayDeque<>() : dropOld(times, windowStart);
            if (recent.size() < MAX_PER_SENDER) {
                recent.addLast(now);
                allowed[0] = true;
            }
            return recent;
        });
        return allowed[0];
    }

    private static Deque<Instant> dropOld(Deque<Instant> times, Instant windowStart) {
        while (!times.isEmpty() && !times.peekFirst().isAfter(windowStart)) {
            times.pollFirst();
        }
        return times;
    }

    /** For tests: forget every address. */
    public void clear() {
        attempts.clear();
    }
}
