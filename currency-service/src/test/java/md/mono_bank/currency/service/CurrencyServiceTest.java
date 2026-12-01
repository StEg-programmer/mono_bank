package md.mono_bank.currency.service;

import md.mono_bank.common.client.AuditClient;
import md.mono_bank.common.exception.BusinessException;
import md.mono_bank.currency.dto.NewRateRequest;
import md.mono_bank.currency.dto.RateResponse;
import md.mono_bank.currency.entity.Currency;
import md.mono_bank.currency.entity.ExchangeRate;
import md.mono_bank.currency.repository.CurrencyRepository;
import md.mono_bank.currency.repository.ExchangeRateRepository;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CurrencyServiceTest {

    @Mock
    private CurrencyRepository currencies;
    @Mock
    private ExchangeRateRepository rates;
    @Mock
    private AuditClient audit;

    private CurrencyService service;

    @BeforeEach
    void setUp() {
        service = new CurrencyService(currencies, rates, audit);
        for (String code : new String[] {"MDL", "EUR", "USD"}) {
            Currency c = mock(Currency.class);
            when(c.getCode()).thenReturn(code);
            when(c.isActive()).thenReturn(true);
            when(currencies.findById(code)).thenReturn(Optional.of(c));
        }
        when(rates.save(any(ExchangeRate.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void sameCurrencyRateIsOne() {
        RateResponse rate = service.currentRate("mdl", "MDL");

        assertThat(rate.rate()).isEqualByComparingTo("1");
    }

    @Test
    void latestRateIsReturned() {
        when(rates.findTopByBaseCurrencyAndQuoteCurrencyOrderByCreatedAtDesc("MDL", "EUR"))
                .thenReturn(Optional.of(new ExchangeRate("MDL", "EUR", new BigDecimal("0.05200000"))));

        RateResponse rate = service.currentRate("MDL", "EUR");

        assertThat(rate.base()).isEqualTo("MDL");
        assertThat(rate.quote()).isEqualTo("EUR");
        assertThat(rate.rate()).isEqualByComparingTo("0.052");
    }

    @Test
    void missingRateIs404() {
        when(rates.findTopByBaseCurrencyAndQuoteCurrencyOrderByCreatedAtDesc("USD", "EUR")).thenReturn(Optional.empty());

        assertBusiness(() -> service.currentRate("USD", "EUR"), 404, "RATE_NOT_FOUND");
    }

    @Test
    void unknownCurrencyIs422() {
        when(currencies.findById("GBP")).thenReturn(Optional.empty());

        assertBusiness(() -> service.currentRate("GBP", "MDL"), 422, "CURRENCY_NOT_SUPPORTED");
    }

    @Test
    void newRateIsSavedAsNewHistoryRow() {
        RateResponse saved = service.setRate(new NewRateRequest("eur", "mdl", new BigDecimal("19.50")), UUID.randomUUID());

        assertThat(saved.base()).isEqualTo("EUR");
        assertThat(saved.quote()).isEqualTo("MDL");
        assertThat(saved.rate()).isEqualByComparingTo("19.50");
        verify(rates).save(any(ExchangeRate.class));
    }

    @Test
    void rateForSameCurrencyCannotBeSet() {
        assertBusiness(() -> service.setRate(new NewRateRequest("MDL", "MDL", BigDecimal.ONE), UUID.randomUUID()),
                422, "SAME_CURRENCY");
        verify(rates, never()).save(any());
    }

    private static void assertBusiness(ThrowingCallable call, int status, String code) {
        assertThatThrownBy(call).isInstanceOfSatisfying(BusinessException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(status);
            assertThat(e.getCode()).isEqualTo(code);
        });
    }
}
