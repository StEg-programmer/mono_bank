package md.mono_bank.gateway;

import com.sun.net.httpserver.HttpServer;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

import static org.assertj.core.api.Assertions.assertThat;

/** Exercises actual Gateway route configuration against an HTTP upstream; no databases. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
class GatewayRoutingTest {
    private static final AtomicInteger HITS = new AtomicInteger();
    private static final HttpServer UPSTREAM = startUpstream();

    @Autowired
    private WebTestClient client;

    @Value("${app.jwt.secret}")
    private String jwtSecret;

    /** Токен, подписанный тем же секретом, что использует Auth. */
    private String token() {
        return Jwts.builder()
                .subject(UUID.randomUUID().toString())
                .claim("customerId", UUID.randomUUID().toString())
                .claim("role", "CUSTOMER")
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8)))
                .compact();
    }

    private static HttpServer startUpstream() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/", exchange -> {
                HITS.incrementAndGet();
                byte[] body = exchange.getRequestURI().toString().getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "text/plain");
                exchange.sendResponseHeaders(200, body.length);
                try (var output = exchange.getResponseBody()) {
                    output.write(body);
                }
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException("Cannot start test upstream", e);
        }
    }

    @DynamicPropertySource
    static void serviceUrls(DynamicPropertyRegistry registry) {
        String url = "http://127.0.0.1:" + UPSTREAM.getAddress().getPort();
        for (String service : new String[] {
                "auth", "customer", "account", "card", "currency",
                "credit", "limit", "document", "notification", "audit"}) {
            registry.add(service.toUpperCase() + "_SERVICE_URL", () -> url);
        }
    }

    @AfterAll
    static void stopUpstream() {
        UPSTREAM.stop(0);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "/api/auth", "/api/auth/ping", "/api/customers/ping",
        "/api/accounts", "/api/accounts/ping", "/api/transfers",
        "/api/transfers/exchange", "/api/transactions?accountId=test",
        "/api/cards/ping", "/api/currencies/ping", "/api/credits/ping",
        "/api/limits/ping", "/api/documents/ping",
        "/api/notifications/ping", "/api/audit/ping"
    })
    void forwardsOnlyAllowedPublicPathsWithoutRewriting(String path) {
        client.get().uri(path).header("Authorization", "Bearer " + token())
                .exchange().expectStatus().isOk()
                .expectBody(String.class).isEqualTo(path);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/accounts", "/api/transfers", "/api/customers/me"})
    void protectedPathsWithoutTokenGetJson401AndNeverReachUpstream(String path) {
        int before = HITS.get();
        client.get().uri(path).exchange()
                .expectStatus().isUnauthorized()
                .expectBody().jsonPath("$.code").isEqualTo("UNAUTHORIZED");
        client.get().uri(path).header("Authorization", "Bearer not-a-real-token").exchange()
                .expectStatus().isUnauthorized();
        assertThat(HITS.get()).isEqualTo(before);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/auth/register", "/api/auth/login", "/api/accounts/ping"})
    void openPathsWorkWithoutToken(String path) {
        client.get().uri(path).exchange().expectStatus().isOk();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "/internal", "/internal/accounts/operations", "/internal/customers/test",
        "/internal/validation/ping", "/api/validation/ping", "/api/unknown/ping"
    })
    void internalAndUnknownPathsNeverReachUpstream(String path) {
        int before = HITS.get();
        client.get().uri(path).exchange().expectStatus().isNotFound();
        client.post().uri(path).exchange().expectStatus().isNotFound();
        assertThat(HITS.get()).isEqualTo(before);
    }
}
