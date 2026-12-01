package md.mono_bank.currency.service;

import md.mono_bank.common.client.AuditClient;
import md.mono_bank.common.exception.BusinessException;
import md.mono_bank.currency.dto.CurrencyResponse;
import md.mono_bank.currency.dto.NewRateRequest;
import md.mono_bank.currency.dto.RateResponse;
import md.mono_bank.currency.entity.Currency;
import md.mono_bank.currency.entity.ExchangeRate;
import md.mono_bank.currency.repository.CurrencyRepository;
import md.mono_bank.currency.repository.ExchangeRateRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class CurrencyService {

    private final CurrencyRepository currencies;
    private final ExchangeRateRepository rates;
    private final AuditClient audit;

    public CurrencyService(CurrencyRepository currencies, ExchangeRateRepository rates, AuditClient audit) {
        this.currencies = currencies;
        this.rates = rates;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<CurrencyResponse> all() {
        return currencies.findAll().stream()
                .map(c -> new CurrencyResponse(c.getCode(), c.getName(), c.isActive()))
                .toList();
    }

    /** Текущий курс пары. Для одинаковых валют курс 1. */
    @Transactional(readOnly = true)
    public RateResponse currentRate(String base, String quote) {
        String b = normalize(base);
        String q = normalize(quote);
        requireActive(b);
        requireActive(q);
        if (b.equals(q)) {
            return new RateResponse(b, q, BigDecimal.ONE, Instant.now());
        }
        ExchangeRate rate = rates.findTopByBaseCurrencyAndQuoteCurrencyOrderByCreatedAtDesc(b, q)
                .orElseThrow(() -> BusinessException.notFound("RATE_NOT_FOUND", "Курс " + b + "→" + q + " не задан"));
        return toResponse(rate);
    }

    /** Сотрудник задаёт новый курс. Старые строки остаются в истории. */
    @Transactional
    public RateResponse setRate(NewRateRequest req, UUID employeeId) {
        String b = normalize(req.base());
        String q = normalize(req.quote());
        if (b.equals(q)) {
            throw BusinessException.unprocessable("SAME_CURRENCY", "Курс задаётся для разных валют");
        }
        requireActive(b);
        requireActive(q);
        ExchangeRate saved = rates.save(new ExchangeRate(b, q, req.rate()));
        audit.log("RATE_CHANGED", employeeId, null, saved.getId(),
                Map.of("base", b, "quote", q, "rate", req.rate().toPlainString()));
        return toResponse(saved);
    }

    private void requireActive(String code) {
        Currency c = currencies.findById(code)
                .orElseThrow(() -> BusinessException.unprocessable("CURRENCY_NOT_SUPPORTED", "Валюта " + code + " не поддерживается"));
        if (!c.isActive()) {
            throw BusinessException.unprocessable("CURRENCY_NOT_SUPPORTED", "Валюта " + code + " отключена");
        }
    }

    private static String normalize(String code) {
        return code == null ? "" : code.trim().toUpperCase();
    }

    private static RateResponse toResponse(ExchangeRate r) {
        return new RateResponse(r.getBaseCurrency(), r.getQuoteCurrency(), r.getRate(), r.getCreatedAt());
    }
}
