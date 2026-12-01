package md.mono_bank.validation.controller;

import io.swagger.v3.oas.annotations.Operation;
import md.mono_bank.common.dto.PingResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class PingController {

    @Operation(summary = "Local scaffold liveness; no dependency or authorization checks")
    @GetMapping({"/ping", "/internal/validation/ping"})
    public PingResponse ping() {
        return new PingResponse("validation-service", "UP");
    }
}
