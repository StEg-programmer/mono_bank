package md.mono_bank.validation.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import md.mono_bank.common.ApiException;
import md.mono_bank.validation.client.CustomerClient;
import md.mono_bank.validation.dto.CardAdmissionRequest;
import md.mono_bank.validation.dto.CreditAdmissionRequest;
import md.mono_bank.validation.dto.CustomerCreditProfile;
import md.mono_bank.validation.dto.CustomerStatusResponse;
import md.mono_bank.validation.dto.TransferAdmissionRequest;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AdmissionServiceTest {
    private final CustomerClient customers = mock(CustomerClient.class);
    private final UUID customer = UUID.randomUUID();
    private final AdmissionService service = new AdmissionService(customers,
            Clock.fixed(Instant.parse("2026-12-01T12:00:00Z"), ZoneOffset.UTC));

    @Test
    void cardRefusalsAreCollectedAndExpiryDayIsInclusive() {
        when(customers.getStatus(customer)).thenReturn(new CustomerStatusResponse("ACTIVE"));
        assertThat(service.card(new CardAdmissionRequest(customer, "ACTIVE", LocalDate.of(2026, 12, 1),
                "ACTIVE", "MDL", BigDecimal.ONE)).allowed()).isTrue();
        assertThat(service.card(new CardAdmissionRequest(customer, "BLOCKED", LocalDate.of(2026, 11, 30),
                "BLOCKED", "MDL", BigDecimal.ZERO)).reasons())
                .containsExactly("CARD_BLOCKED", "CARD_EXPIRED", "ACCOUNT_BLOCKED", "AMOUNT_NOT_POSITIVE");
    }

    @Test
    void creditNeedsVerificationOwnershipCurrencyAndLimit() {
        when(customers.getCreditProfile(customer)).thenReturn(new CustomerCreditProfile("BLOCKED", "UNVERIFIED"));
        assertThat(service.credit(new CreditAdmissionRequest(customer, "EUR", false, false,
                List.of("INCOME_TOO_LOW"))).reasons())
                .containsExactly("CUSTOMER_BLOCKED", "CUSTOMER_UNVERIFIED", "ACCOUNT_NOT_OWNED",
                        "ACCOUNT_CURRENCY_NOT_MDL", "INCOME_TOO_LOW");
    }

    @Test
    void unavailableCustomerIsNotAnAllowedDecision() {
        when(customers.getStatus(customer)).thenThrow(ApiException.unavailable());
        assertThatThrownBy(() -> service.transfer(new TransferAdmissionRequest(customer)))
                .isInstanceOf(ApiException.class).extracting(exception -> ((ApiException) exception).status())
                .isEqualTo(503);
    }
}
