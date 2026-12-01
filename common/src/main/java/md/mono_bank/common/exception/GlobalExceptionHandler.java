package md.mono_bank.common.exception;

import md.mono_bank.common.dto.ErrorResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.Instant;
import java.util.stream.Collectors;

/**
 * Превращает любые исключения в единый JSON {status, code, message, timestamp}.
 * Подключается в MVC-сервисах через @Import(GlobalExceptionHandler.class).
 * В Gateway (WebFlux) НЕ подключать.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ErrorResponse> handleBusiness(BusinessException e) {
        return build(e.getStatus(), e.getCode(), e.getMessage());
    }

    /** Не прошла проверка полей DTO (@NotBlank, @Email, @Positive ...). */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException e) {
        String message = e.getBindingResult().getFieldErrors().stream()
                .map(f -> f.getField() + ": " + f.getDefaultMessage())
                .collect(Collectors.joining("; "));
        return build(400, "VALIDATION_ERROR", message);
    }

    /** Кривой JSON или неизвестное значение enum в теле запроса. */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleBadJson(HttpMessageNotReadableException e) {
        return build(400, "BAD_REQUEST", "Некорректный JSON в теле запроса");
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleOther(Exception e) {
        // Стандартные ошибки Spring (нет адреса, не тот метод, нет заголовка) уже знают свой код
        if (e instanceof org.springframework.web.ErrorResponse springError) {
            int status = springError.getStatusCode().value();
            return build(status, "HTTP_" + status, e.getMessage());
        }
        log.error("Неожиданная ошибка", e);
        return build(500, "INTERNAL_ERROR", "Внутренняя ошибка сервера");
    }

    private ResponseEntity<ErrorResponse> build(int status, String code, String message) {
        return ResponseEntity.status(status)
                .body(new ErrorResponse(status, code, message, Instant.now()));
    }
}
