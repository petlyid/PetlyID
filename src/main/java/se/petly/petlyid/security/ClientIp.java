package se.petly.petlyid.security;

import jakarta.servlet.http.HttpServletRequest;

import java.util.regex.Pattern;

/**
 * The visitor's address, for rate limiting.
 *
 * On Render, requests pass through Cloudflare, which sets True-Client-IP to the address it
 * actually got the connection from. X-Forwarded-For (what request.getRemoteAddr() is built
 * from with server.forward-headers-strategy=framework) is passed on as the visitor sent it,
 * with the real address added at the end, so its first entry can be anything the visitor
 * likes. A limit keyed on that could be dodged by sending a new made-up address each time.
 *
 * Without True-Client-IP (locally, in tests) getRemoteAddr() is used, which is never worse
 * than before.
 */
public final class ClientIp {

    static final String UNKNOWN = "unknown";

    /** Digits, hex letters, dots and colons: IPv4 and IPv6. Anything else is ignored. */
    private static final Pattern IP = Pattern.compile("[0-9A-Fa-f.:]{2,45}");

    private ClientIp() {
    }

    public static String of(HttpServletRequest request) {
        String fromCloudflare = request.getHeader("True-Client-IP");
        if (fromCloudflare != null && IP.matcher(fromCloudflare.trim()).matches()) {
            return fromCloudflare.trim().toLowerCase();
        }
        String remote = request.getRemoteAddr();
        return remote == null || remote.isBlank() ? UNKNOWN : remote.toLowerCase();
    }
}
