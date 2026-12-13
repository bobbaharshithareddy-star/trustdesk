package com.trustdesk.auth;

import com.trustdesk.config.TrustDeskProperties;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;

/**
 * Stateless demo tokens: base64url("username|role|expiresEpoch") + "." + HMAC-SHA256 signature.
 * Simple and dependency-free; swap for JWT/OIDC in production.
 */
@Service
public class TokenService {

    private final TrustDeskProperties props;
    private final byte[] secret;

    public TokenService(TrustDeskProperties props) {
        this.props = props;
        this.secret = props.getAuth().getTokenSecret().getBytes(StandardCharsets.UTF_8);
    }

    public Optional<AuthUser> login(String username, String password) {
        return props.getAuth().getUsers().stream()
                .filter(u -> u.getUsername().equals(username)
                        && MessageDigest.isEqual(u.getPassword().getBytes(StandardCharsets.UTF_8),
                        (password == null ? "" : password).getBytes(StandardCharsets.UTF_8)))
                .findFirst()
                .map(u -> new AuthUser(u.getUsername(), u.getRole()));
    }

    public String issue(AuthUser user) {
        long exp = Instant.now().plusSeconds(props.getAuth().getTokenTtlMinutes() * 60).getEpochSecond();
        String payload = user.username() + "|" + user.role() + "|" + exp;
        String encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        return encoded + "." + sign(encoded);
    }

    public Optional<AuthUser> verify(String token) {
        if (token == null || !token.contains(".")) return Optional.empty();
        String[] parts = token.split("\\.", 2);
        if (!MessageDigest.isEqual(sign(parts[0]).getBytes(StandardCharsets.UTF_8), parts[1].getBytes(StandardCharsets.UTF_8))) {
            return Optional.empty();
        }
        try {
            String[] fields = new String(Base64.getUrlDecoder().decode(parts[0]), StandardCharsets.UTF_8).split("\\|");
            if (fields.length != 3 || Long.parseLong(fields[2]) < Instant.now().getEpochSecond()) return Optional.empty();
            return Optional.of(new AuthUser(fields[0], fields[1]));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    public long ttlSeconds() {
        return props.getAuth().getTokenTtlMinutes() * 60;
    }

    private String sign(String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("Token signing failed", e);
        }
    }
}
