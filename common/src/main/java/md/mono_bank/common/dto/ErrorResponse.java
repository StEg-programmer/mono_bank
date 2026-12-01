package md.mono_bank.common.dto;

import java.time.Instant;

/** Agreed v2.1 error shape; exception handling will be added with business APIs. */
public record ErrorResponse(int status, String code, String message, Instant timestamp) {
}
