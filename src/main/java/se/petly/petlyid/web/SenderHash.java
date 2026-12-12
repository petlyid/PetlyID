package se.petly.petlyid.web;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.HexFormat;

/**
 * Turns a visitor's IP address into a value that can be counted for rate limits but not
 * turned back into the address. A plain SHA-256 is not enough: there are only about four
 * billion IPv4 addresses, so anyone with the database could try them all in minutes.
 * HMAC with a secret key stops that, as long as the key isn't in the database too.
 *
 * The key is IP_HASH_SECRET. Without it a random key is made at every start, which is fine:
 * the hashes are only needed for an hour.
 */
@Component
public class SenderHash {

    private static final String ALGORITHM = "HmacSHA256";

    private final SecretKeySpec key;

    public SenderHash(@Value("${app.ip-hash-secret:}") String secret) {
        byte[] bytes;
        if (secret == null || secret.isBlank()) {
            bytes = new byte[32];
            new SecureRandom().nextBytes(bytes);
        } else {
            bytes = secret.getBytes(StandardCharsets.UTF_8);
        }
        this.key = new SecretKeySpec(bytes, ALGORITHM);
    }

    public String of(String ip) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(key);
            return HexFormat.of().formatHex(mac.doFinal(String.valueOf(ip).getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e); // every Java has HmacSHA256
        }
    }
}
