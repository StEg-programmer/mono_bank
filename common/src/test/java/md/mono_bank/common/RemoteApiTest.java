package md.mono_bank.common;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import md.mono_bank.common.dto.AccountOperationRequest;
import md.mono_bank.common.dto.AccountOperationResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RemoteApiTest {
    private HttpServer server;
    private String response;
    private int status;
    private final UUID transactionId = UUID.randomUUID();

    @BeforeEach
    void start() throws Exception {
        status = 200;
        response = "{\"id\":\"" + transactionId + "\"}";
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            assertTrue(exchange.getRequestHeaders().getFirst("Content-Type").startsWith("application/json"));
            assertTrue(new ObjectMapper().readTree(exchange.getRequestBody()).hasNonNull("operationId"));
            byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            try (var output = exchange.getResponseBody()) {
                output.write(bytes);
            }
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void sendsJsonAndDeserializesTypedAcknowledgement() {
        assertEquals(transactionId, send().id());
    }

    @Test
    void businessRefusalPreservesStatusAndCode() {
        status = 422;
        response = "{\"code\":\"INSUFFICIENT_FUNDS\",\"message\":\"No money\"}";
        ApiException error = assertThrows(ApiException.class, this::send);
        assertEquals(422, error.status());
        assertEquals("INSUFFICIENT_FUNDS", error.code());
    }

    @Test
    void serverFailureRemainsUnavailableForTheTypedClientToInterpret() {
        status = 500;
        response = "{}";
        assertEquals(503, assertThrows(ApiException.class, this::send).status());
    }

    private AccountOperationResponse send() {
        return new RemoteApi(new ObjectMapper()).post("http://127.0.0.1:" + server.getAddress().getPort(),
                "/internal/accounts/operations", new AccountOperationRequest(UUID.randomUUID(), "CARD_PAYMENT",
                        UUID.randomUUID(), UUID.randomUUID(), new BigDecimal("25.00")),
                AccountOperationResponse.class);
    }
}
