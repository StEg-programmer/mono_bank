package md.mono_bank.common.http;

import md.mono_bank.common.dto.ErrorResponse;
import md.mono_bank.common.exception.BusinessException;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.function.Supplier;

/**
 * Помощник для вызовов других сервисов по правилам ТЗ (раздел 7.7):
 *  - сосед ответил 4xx  → та же ошибка пробрасывается дальше без искажений;
 *  - 5xx, таймаут, нет соединения → 503 SERVICE_UNAVAILABLE.
 */
public final class InternalHttp {

    private InternalHttp() {
    }

    /** RestClient с таймаутами. builder — RestClient.Builder из Spring Boot (с настроенным Jackson). */
    public static RestClient client(RestClient.Builder builder, String baseUrl, int connectMs, int readMs) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(connectMs);
        factory.setReadTimeout(readMs);
        return builder.clone().baseUrl(baseUrl).requestFactory(factory).build();
    }

    /** Обычный клиент: 1 с на подключение, 3 с на ответ. */
    public static RestClient client(RestClient.Builder builder, String baseUrl) {
        return client(builder, baseUrl, 1000, 3000);
    }

    /**
     * Выполнить вызов соседа.
     * Пример: InternalHttp.call("customer-service", () -> rest.get().uri(...).retrieve().body(X.class));
     */
    public static <T> T call(String serviceName, Supplier<T> request) {
        try {
            return request.get();
        } catch (HttpClientErrorException e) {
            throw toBusiness(e);
        } catch (RestClientException e) {
            throw new BusinessException(503, "SERVICE_UNAVAILABLE", serviceName + " недоступен");
        }
    }

    /** 4xx соседа → BusinessException с его же статусом и кодом. */
    private static BusinessException toBusiness(HttpClientErrorException e) {
        int status = e.getStatusCode().value();
        try {
            ErrorResponse body = e.getResponseBodyAs(ErrorResponse.class);
            if (body != null && body.code() != null) {
                return new BusinessException(status, body.code(), body.message());
            }
        } catch (RuntimeException ignored) {
            // тело не в нашем формате — ниже вернём общий код
        }
        return new BusinessException(status, "HTTP_" + status, e.getStatusText());
    }
}
