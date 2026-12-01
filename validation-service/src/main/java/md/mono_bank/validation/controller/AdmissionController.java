package md.mono_bank.validation.controller;

import jakarta.validation.Valid;
import md.mono_bank.validation.dto.AdmissionResponse;
import md.mono_bank.validation.dto.CardAdmissionRequest;
import md.mono_bank.validation.dto.CreditAdmissionRequest;
import md.mono_bank.validation.dto.TransferAdmissionRequest;
import md.mono_bank.validation.service.AdmissionService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/validation")
public class AdmissionController {
    private final AdmissionService service;

    public AdmissionController(AdmissionService service) {
        this.service = service;
    }

    @PostMapping("/transfer")
    public AdmissionResponse transfer(@Valid @RequestBody TransferAdmissionRequest request) {
        return service.transfer(request);
    }

    @PostMapping("/card-payment")
    public AdmissionResponse card(@Valid @RequestBody CardAdmissionRequest request) {
        return service.card(request);
    }

    @PostMapping("/credit")
    public AdmissionResponse credit(@Valid @RequestBody CreditAdmissionRequest request) {
        return service.credit(request);
    }
}
