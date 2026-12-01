package md.mono_bank.validation.dto;

import java.util.List;

public record AdmissionResponse(
        boolean allowed,
        List<String> reasons) {
}
