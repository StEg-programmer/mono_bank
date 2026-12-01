package md.mono_bank.card.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record AdmissionResponse(
        Boolean allowed,
        List<String> reasons) {
}
