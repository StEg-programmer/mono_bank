package md.mono_bank.common.exception;

/**
 * Бизнес-ошибка с HTTP-статусом и стабильным кодом.
 * Пример: throw new BusinessException(422, "INSUFFICIENT_FUNDS", "Недостаточно средств");
 */
public class BusinessException extends RuntimeException {

    private final int status;
    private final String code;

    public BusinessException(int status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public int getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }

    // Короткие фабрики для самых частых случаев

    public static BusinessException notFound(String code, String message) {
        return new BusinessException(404, code, message);
    }

    public static BusinessException conflict(String code, String message) {
        return new BusinessException(409, code, message);
    }

    public static BusinessException unprocessable(String code, String message) {
        return new BusinessException(422, code, message);
    }

    public static BusinessException forbidden() {
        return new BusinessException(403, "FORBIDDEN", "Недостаточно прав");
    }
}
