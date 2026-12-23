package app.shuttle;

import jakarta.servlet.http.HttpServletRequest;
import java.net.InetAddress;
import java.net.UnknownHostException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Accept a single address only from the explicitly configured immediate proxy. */
@Component
class ClientAddress {
    private final String trustedProxy;

    ClientAddress(@Value("${SHUTTLE_TRUSTED_PROXY:}") String trustedProxy) {
        this.trustedProxy = trustedProxy.isBlank() ? "" : normalize(trustedProxy);
        if (!trustedProxy.isBlank() && this.trustedProxy == null)
            throw new IllegalArgumentException("SHUTTLE_TRUSTED_PROXY must be an IP address");
    }

    String resolve(HttpServletRequest request) {
        String peer = request.getRemoteAddr();
        if (trustedProxy.isEmpty() || !trustedProxy.equals(normalize(peer))) return peer;
        String forwarded = normalize(request.getHeader("X-Forwarded-For"));
        return forwarded == null ? peer : forwarded;
    }

    private static String normalize(String address) {
        if (address == null || address.length() > 45) return null;
        boolean ipv4 = address.matches("(?:[0-9]{1,3}\\.){3}[0-9]{1,3}");
        boolean ipv6 = address.contains(":") && address.matches("[0-9a-fA-F:.]+");
        if (!ipv4 && !ipv6) return null;
        try {
            return InetAddress.getByName(address).getHostAddress();
        } catch (UnknownHostException invalid) {
            return null;
        }
    }
}
