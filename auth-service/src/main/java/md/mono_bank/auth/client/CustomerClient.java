package md.mono_bank.auth.client;

import md.mono_bank.common.http.InternalHttp;
import org.springframework.web.client.RestClient;

import java.time.LocalDate;
import java.util.UUID;

/** Вызов Customer: создать профиль при регистрации. */
public class CustomerClient {

    private final RestClient rest;

    public CustomerClient(RestClient rest) {
        this.rest = rest;
    }

    /** Повтор с тем же userId безопасен: Customer вернёт уже созданный профиль. */
    public CustomerCreated create(UUID userId, String firstName, String lastName, String email,
                                  String phone, LocalDate birthDate) {
        return InternalHttp.call("customer-service", () -> rest.post()
                .uri("/internal/customers")
                .body(new CreateCustomerRequest(userId, firstName, lastName, email, phone, birthDate))
                .retrieve()
                .body(CustomerCreated.class));
    }

    public record CreateCustomerRequest(UUID userId, String firstName, String lastName, String email,
                                        String phone, LocalDate birthDate) {
    }

    /** Из ответа Customer нам нужен только id. Остальные поля Jackson пропустит. */
    public record CustomerCreated(UUID id) {
    }
}
