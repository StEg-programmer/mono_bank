package md.mono_bank.notification.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import java.util.UUID;
import org.springframework.web.client.RestClient;

public class CustomerClient {
    private final RestClient rest;

    public CustomerClient(RestClient rest) {
        this.rest = rest;
    }

    public String email(UUID customerId) {
        CustomerContact contact = rest.get().uri("/internal/customers/{id}", customerId)
                .retrieve().body(CustomerContact.class);
        if (contact == null || contact.email() == null || contact.email().isBlank()) {
            throw new IllegalStateException("Customer response has no email");
        }
        try {
            new InternetAddress(contact.email(), true).validate();
        } catch (AddressException e) {
            throw new IllegalStateException("Customer response has an invalid email", e);
        }
        return contact.email();
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record CustomerContact(String email) {
    }
}
