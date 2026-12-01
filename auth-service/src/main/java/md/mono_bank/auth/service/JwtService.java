package md.mono_bank.auth.service;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import md.mono_bank.auth.entity.User;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;

/**
 * Создаёт JWT. Внутри: sub = userId, customerId, role, срок жизни.
 * Gateway проверяет подпись тем же секретом и раскладывает данные по заголовкам X-*.
 */
@Service
public class JwtService {

    private final SecretKey key;
    private final Duration ttl;

    public JwtService(@Value("${app.jwt.secret}") String secret,
                      @Value("${app.jwt.ttl-minutes}") long ttlMinutes) {
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8)); // HS256, нужно ≥ 32 байт
        this.ttl = Duration.ofMinutes(ttlMinutes);
    }

    public String createToken(User user) {
        Instant now = Instant.now();
        var builder = Jwts.builder()
                .subject(user.getId().toString())
                .claim("role", user.getRole().name())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(ttl)))
                .signWith(key);
        if (user.getCustomerId() != null) {
            builder.claim("customerId", user.getCustomerId().toString());
        }
        return builder.compact();
    }

    public long ttlSeconds() {
        return ttl.toSeconds();
    }
}
