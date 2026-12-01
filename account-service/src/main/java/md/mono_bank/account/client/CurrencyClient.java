package md.mono_bank.account.client;

import md.mono_bank.common.http.InternalHttp;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;

/** Currency: текущий курс для обмена. */
public class CurrencyClient {

    private final RestClient rest;

    public CurrencyClient(RestClient rest) {
        this.rest = rest;
    }

    public BigDecimal rate(String base, String quote) {
        Rate r = InternalHttp.call("currency-service", () -> rest.get()
                .uri(uri -> uri.path("/internal/currencies/rates")
                        .queryParam("base", base).queryParam("quote", quote).build())
                .retrieve()
                .body(Rate.class));
        return r.rate();
    }

    public record Rate(String base, String quote, BigDecimal rate) {
    }
}
