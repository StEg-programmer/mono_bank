package md.mono_bank.common;

import java.util.Set;

public class ApiException extends RuntimeException {
    private final int status;
    private final String code;

    public ApiException(int status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public int status() {
        return status;
    }

    public String code() {
        return code;
    }

    public boolean isDefinitiveMoneyRefusal() {
        return status >= 400 && status < 500
                && !Set.of("OPERATION_IN_PROGRESS", "ALREADY_PROCESSING", "OPERATION_RESULT_UNKNOWN").contains(code);
    }

    public static ApiException notFound() {
        return new ApiException(404, "NOT_FOUND", "Resource not found");
    }

    public static ApiException conflict(String code) {
        return new ApiException(409, code, code);
    }

    public static ApiException rule(String code) {
        return new ApiException(422, code, code);
    }

    public static ApiException unavailable() {
        return new ApiException(503, "SERVICE_UNAVAILABLE", "Required service is unavailable");
    }

    public static ApiException unknown() {
        return new ApiException(503, "OPERATION_RESULT_UNKNOWN", "Repeat with the same operation key");
    }
}
