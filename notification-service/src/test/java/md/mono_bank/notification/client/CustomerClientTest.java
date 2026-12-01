package md.mono_bank.notification.client;

import java.net.SocketTimeoutException;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class CustomerClientTest {
    MockRestServiceServer server;
    CustomerClient client;
    final UUID id = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        var builder = RestClient.builder().baseUrl("http://customer.test");
        server = MockRestServiceServer.bindTo(builder).build();
        client = new CustomerClient(builder.build());
    }

    @Test
    void requestsCorrectCustomerAndReadsOnlyEmail() {
        server.expect(requestTo("http://customer.test/internal/customers/" + id))
                .andRespond(withSuccess(
                        "{\"email\":\"customer@example.test\",\"firstName\":\"Ignored\"}",
                        MediaType.APPLICATION_JSON));
        assertThat(client.email(id)).isEqualTo("customer@example.test");
        server.verify();
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"email\":null}", "{\"email\":\" \"}",
        "{\"email\":\"invalid\"}", "{\"email\":\"a@example.test,b@example.test\"}"})
    void rejectsMissingOrInvalidEmail(String body) {
        server.expect(requestTo("http://customer.test/internal/customers/" + id))
                .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));
        assertThatThrownBy(() -> client.email(id)).isInstanceOf(IllegalStateException.class);
        server.verify();
    }

    @ParameterizedTest
    @ValueSource(ints = {404, 500})
    void httpErrorsCannotBecomeSuccessfulDelivery(int status) {
        server.expect(requestTo("http://customer.test/internal/customers/" + id))
                .andRespond(withStatus(HttpStatus.valueOf(status)));
        assertThatThrownBy(() -> client.email(id)).isInstanceOf(RestClientException.class);
        server.verify();
    }

    @Test
    void connectionOrReadFailurePropagatesToTheDeliveryAttempt() {
        server.expect(requestTo("http://customer.test/internal/customers/" + id))
                .andRespond(withException(new SocketTimeoutException("timeout")));
        assertThatThrownBy(() -> client.email(id)).isInstanceOf(RestClientException.class);
        server.verify();
    }
}
