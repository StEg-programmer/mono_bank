package md.mono_bank.currency.controller;

import jakarta.validation.Valid;
import md.mono_bank.common.http.Headers;
import md.mono_bank.currency.dto.CurrencyResponse;
import md.mono_bank.currency.dto.NewRateRequest;
import md.mono_bank.currency.dto.RateResponse;
import md.mono_bank.currency.service.CurrencyService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/currencies")
public class CurrencyController {

    private final CurrencyService service;

    public CurrencyController(CurrencyService service) {
        this.service = service;
    }

    @GetMapping
    public List<CurrencyResponse> all() {
        return service.all();
    }

    /** Пример: GET /api/currencies/rates?base=MDL&quote=EUR */
    @GetMapping("/rates")
    public RateResponse rate(@RequestParam String base, @RequestParam String quote) {
        return service.currentRate(base, quote);
    }

    /** Только сотрудник. */
    @PostMapping("/rates")
    @ResponseStatus(HttpStatus.CREATED)
    public RateResponse setRate(@RequestHeader(Headers.ROLE) String role,
                                @RequestHeader(Headers.USER_ID) UUID employeeId,
                                @Valid @RequestBody NewRateRequest request) {
        Headers.requireEmployee(role);
        return service.setRate(request, employeeId);
    }
}
