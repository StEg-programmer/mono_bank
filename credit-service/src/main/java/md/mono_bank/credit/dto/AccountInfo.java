package md.mono_bank.credit.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = true)
public record AccountInfo(
        UUID customerId,
        String currency,
        String status) {
}
