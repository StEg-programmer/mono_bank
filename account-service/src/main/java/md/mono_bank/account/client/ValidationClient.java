package md.mono_bank.account.client;

import md.mono_bank.common.http.InternalHttp;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.UUID;

/** Validation (сервис разработчика B): можно ли клиенту выполнять операции. */
public class ValidationClient {

    private final RestClient rest;

    public ValidationClient(RestClient rest) {
        this.rest = rest;
    }

    public Result checkTransfer(UUID customerId) {
        return InternalHttp.call("validation-service", () -> rest.post()
                .uri("/internal/validation/transfer")
                .body(new Request(customerId))
                .retrieve()
                .body(Result.class));
    }

    public record Request(UUID customerId) {
    }

    /** allowed=false — это обычный отказ (HTTP 200), причины в reasons. */
    public record Result(boolean allowed, List<String> reasons) {

        public String firstReason() {
            return reasons == null || reasons.isEmpty() ? "OPERATION_NOT_ALLOWED" : reasons.get(0);
        }
    }
}
