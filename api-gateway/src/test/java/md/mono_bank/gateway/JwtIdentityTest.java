package md.mono_bank.gateway;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import md.mono_bank.gateway.config.JwtAuthenticationFilter;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import static org.assertj.core.api.Assertions.assertThat;

class JwtIdentityTest {
    private static final String SECRET = "integration-unit-test-secret-at-least-32-characters";
    private final JwtAuthenticationFilter filter = new JwtAuthenticationFilter(SECRET);

    @Test
    void signedIdentityReplacesAllSpoofedIdentityHeaders() {
        UUID user = UUID.randomUUID();
        UUID customer = UUID.randomUUID();
        String token = token(user, customer);
        var exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/api/cards")
                .header("Authorization", "Bearer " + token)
                .header("X-User-Id", UUID.randomUUID().toString())
                .header("X-Customer-Id", UUID.randomUUID().toString())
                .header("X-Role", "EMPLOYEE"));
        var forwarded = new AtomicReference<ServerWebExchange>();
        filter.filter(exchange, next -> {
            forwarded.set(next);
            return Mono.empty();
        }).block();

        var headers = forwarded.get().getRequest().getHeaders();
        assertThat(headers.get("X-User-Id")).containsExactly(user.toString());
        assertThat(headers.get("X-Customer-Id")).containsExactly(customer.toString());
        assertThat(headers.get("X-Role")).containsExactly("CUSTOMER");
    }

    @Test
    void customerTokenWithoutCustomerIdCannotTurnAnOwnedReadIntoAnEmployeeRead() {
        var exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/api/accounts/" + UUID.randomUUID())
                .header("Authorization", "Bearer " + token(UUID.randomUUID(), null)));
        var forwarded = new AtomicReference<ServerWebExchange>();
        filter.filter(exchange, next -> {
            forwarded.set(next);
            return Mono.empty();
        }).block();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(forwarded.get()).isNull();
    }

    private String token(UUID user, UUID customer) {
        return Jwts.builder().subject(user.toString()).claim("role", "CUSTOMER")
                .claim("customerId", customer == null ? null : customer.toString())
                .expiration(new Date(System.currentTimeMillis() + 60000))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8))).compact();
    }
}
