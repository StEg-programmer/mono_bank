package md.mono_bank.currency.controller;

import md.mono_bank.currency.dto.RateResponse;
import md.mono_bank.currency.service.CurrencyService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Внутренний API: Account берёт курс для обмена. */
@RestController
@RequestMapping("/internal/currencies")
public class InternalCurrencyController {

    private final CurrencyService service;

    public InternalCurrencyController(CurrencyService service) {
        this.service = service;
    }

    @GetMapping("/rates")
    public RateResponse rate(@RequestParam String base, @RequestParam String quote) {
        return service.currentRate(base, quote);
    }
}
