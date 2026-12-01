package md.mono_bank.common.dto;

/** Liveness only: does not check databases or downstream services. */
public record PingResponse(String service, String status) {
}
