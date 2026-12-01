package md.mono_bank.validation.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;



@JsonIgnoreProperties(ignoreUnknown = true)
public record CustomerStatusResponse(
        String status) {
}
