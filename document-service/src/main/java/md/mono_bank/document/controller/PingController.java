package md.mono_bank.document.controller;

import io.swagger.v3.oas.annotations.Operation;
import md.mono_bank.common.dto.PingResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class PingController {

    @Operation(summary = "Local scaffold liveness; no dependency or authorization checks")
    @GetMapping({"/ping", "/api/documents/ping"})
    public PingResponse ping() {
        return new PingResponse("document-service", "UP");
    }
}
