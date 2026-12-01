package md.mono_bank.account.client;

import md.mono_bank.common.http.InternalHttp;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;

/** Limit (сервис разработчика B): лимиты операций для валюты. */
public class LimitClient {

    private final RestClient rest;

    public LimitClient(RestClient rest) {
        this.rest = rest;
    }

    public OperationLimits get(String currency) {
        return InternalHttp.call("limit-service", () -> rest.get()
                .uri(uri -> uri.path("/internal/limits/operations").queryParam("currency", currency).build())
                .retrieve()
                .body(OperationLimits.class));
    }

    /** singleLimit — максимум за одну операцию, dailyLimit — за сутки с одного счёта. */
    public record OperationLimits(String currency, BigDecimal singleLimit, BigDecimal dailyLimit) {
    }
}
