package md.mono_bank.document.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;



@JsonIgnoreProperties(ignoreUnknown = true)
public record CustomerNameResponse(
        String firstName,
        String lastName) {
}
