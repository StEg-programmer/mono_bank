package md.mono_bank.notification.controller;

import java.time.Instant;
import md.mono_bank.common.ApiException;
import md.mono_bank.common.dto.ErrorResponse;
import md.mono_bank.notification.service.NotificationNotFoundException;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/** MVC advice stays local; common remains independent of MVC and WebFlux. */
@RestControllerAdvice
public class NotificationExceptionHandler extends ResponseEntityExceptionHandler {
    @ExceptionHandler(ApiException.class)
    ResponseEntity<ErrorResponse> access(ApiException e) {
        return ResponseEntity.status(e.status()).body(error(e.status(), e.code(), e.getMessage()));
    }

    @ExceptionHandler(NotificationNotFoundException.class)
    ResponseEntity<ErrorResponse> notFound(NotificationNotFoundException e) {
        return ResponseEntity.status(404).body(error(404, "NOT_FOUND", e.getMessage()));
    }

    @ExceptionHandler(DataAccessException.class)
    ResponseEntity<ErrorResponse> databaseUnavailable(DataAccessException e) {
        return ResponseEntity.status(503).body(error(503, "SERVICE_UNAVAILABLE",
                "Notification storage is unavailable"));
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        String code = switch (status.value()) {
            case 400 -> "INVALID_REQUEST";
            case 404 -> "NOT_FOUND";
            case 405 -> "METHOD_NOT_ALLOWED";
            case 415 -> "UNSUPPORTED_MEDIA_TYPE";
            default -> "HTTP_ERROR";
        };
        return new ResponseEntity<>(error(status.value(), code, "Invalid request"), headers, status);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ErrorResponse> unexpected(Exception e) {
        logger.error("Unexpected notification error", e);
        return ResponseEntity.internalServerError()
                .body(error(500, "INTERNAL_ERROR", "Unexpected notification error"));
    }

    private ErrorResponse error(int status, String code, String message) {
        return new ErrorResponse(status, code, message, Instant.now());
    }
}
