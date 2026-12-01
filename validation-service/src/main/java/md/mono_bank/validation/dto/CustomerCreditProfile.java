package md.mono_bank.validation.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;



@JsonIgnoreProperties(ignoreUnknown = true)
public record CustomerCreditProfile(
        String status,
        String verificationStatus) {
}
