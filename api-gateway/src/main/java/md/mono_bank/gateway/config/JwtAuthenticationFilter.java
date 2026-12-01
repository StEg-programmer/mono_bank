package md.mono_bank.gateway.config;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/**
 * Проверка JWT на входе в систему (ТЗ, раздел 8.1).
 *
 * 1. Регистрация, вход и /ping открыты для всех.
 * 2. Остальным нужен заголовок Authorization: Bearer <токен>. Нет токена или он плохой → 401 в общем JSON-формате.
 * 3. Из токена берём userId, customerId, роль и кладём в заголовки X-User-Id, X-Customer-Id, X-Role.
 *    Сервисы читают только эти заголовки. Если клиент прислал их сам — удаляем, подделать нельзя.
 *
 * Фильтр срабатывает только для существующих маршрутов: /internal/** сюда не доходит (404 раньше).
 */
@Component
public class JwtAuthenticationFilter implements GlobalFilter, Ordered {

    private static final Set<String> OPEN_PATHS = Set.of("/api/auth/register", "/api/auth/login");
    private static final String USER_ID = "X-User-Id";
    private static final String CUSTOMER_ID = "X-Customer-Id";
    private static final String ROLE = "X-Role";

    private final SecretKey key;

    public JwtAuthenticationFilter(@Value("${app.jwt.secret}") String secret) {
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String path = exchange.getRequest().getPath().value();

        if (OPEN_PATHS.contains(path) || path.endsWith("/ping")) {
            return chain.filter(withUserHeaders(exchange, null));
        }

        String header = exchange.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.startsWith("Bearer ")) {
            return unauthorized(exchange, "Нет токена. Добавьте заголовок Authorization: Bearer <токен>");
        }

        Claims claims;
        try {
            claims = Jwts.parser().verifyWith(key).build()
                    .parseSignedClaims(header.substring("Bearer ".length()).trim())
                    .getPayload();                       // проверяет подпись и срок действия
            UUID.fromString(claims.getSubject());
            String role = claims.get("role", String.class);
            if (!Set.of("CUSTOMER", "EMPLOYEE").contains(role) || claims.getExpiration() == null) {
                throw new IllegalArgumentException("Missing identity claims");
            }
            if ("CUSTOMER".equals(role)) {
                UUID.fromString(claims.get("customerId", String.class));
            }
        } catch (Exception e) {
            return unauthorized(exchange, "Токен недействителен или истёк");
        }
        return chain.filter(withUserHeaders(exchange, claims));
    }

    /** Убирает присланные клиентом X-* заголовки и, если есть токен, ставит настоящие. */
    private ServerWebExchange withUserHeaders(ServerWebExchange exchange, Claims claims) {
        ServerHttpRequest request = exchange.getRequest().mutate()
                .headers(h -> {
                    h.remove(USER_ID);
                    h.remove(CUSTOMER_ID);
                    h.remove(ROLE);
                    if (claims != null) {
                        h.add(USER_ID, claims.getSubject());
                        h.add(ROLE, claims.get("role", String.class));
                        String customerId = claims.get("customerId", String.class);
                        if (customerId != null) {              // у сотрудника customerId нет
                            h.add(CUSTOMER_ID, customerId);
                        }
                    }
                })
                .build();
        return exchange.mutate().request(request).build();
    }

    /** 401 в том же формате, что и все ошибки системы: {status, code, message, timestamp}. */
    private Mono<Void> unauthorized(ServerWebExchange exchange, String message) {
        String json = "{\"status\":401,\"code\":\"UNAUTHORIZED\",\"message\":\"" + message
                + "\",\"timestamp\":\"" + Instant.now() + "\"}";
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(HttpStatus.UNAUTHORIZED);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        DataBuffer buffer = response.bufferFactory().wrap(json.getBytes(StandardCharsets.UTF_8));
        return response.writeWith(Mono.just(buffer));
    }

    /** Раньше маршрутизации. */
    @Override
    public int getOrder() {
        return -1;
    }
}
