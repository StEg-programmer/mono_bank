package md.mono_bank.card.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;



@JsonIgnoreProperties(ignoreUnknown = true)
public record CustomerName(
        String firstName,
        String lastName) {
}
