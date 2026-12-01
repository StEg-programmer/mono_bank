package md.mono_bank.common;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.function.Supplier;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/** Shared finite-timeout JSON transport. Endpoint contracts belong to typed service clients. */
public class RemoteApi {
    private final ObjectMapper mapper;
    private final int readTimeout;

    public RemoteApi(ObjectMapper mapper) {
        this(mapper, 3000);
    }

    public RemoteApi(ObjectMapper mapper, int readTimeout) {
        this.mapper = mapper.copy().enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
        this.readTimeout = readTimeout;
    }

    private RestClient client(String baseUrl) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(1000);
        factory.setReadTimeout(readTimeout);
        return RestClient.builder().baseUrl(baseUrl).requestFactory(factory)
                .messageConverters(converters -> {
                    converters.removeIf(converter -> converter instanceof MappingJackson2HttpMessageConverter);
                    converters.add(new MappingJackson2HttpMessageConverter(mapper));
                }).build();
    }

    public <T> T get(String baseUrl, String path, Class<T> responseType) {
        return call(() -> client(baseUrl).get().uri(path).accept(MediaType.APPLICATION_JSON)
                .retrieve().body(responseType));
    }

    public <T> T post(String baseUrl, String path, Object body, Class<T> responseType) {
        return call(() -> client(baseUrl).post().uri(path).contentType(MediaType.APPLICATION_JSON)
                .body(body).retrieve().body(responseType));
    }

    public void send(String baseUrl, String path, Object body) {
        client(baseUrl).post().uri(path).contentType(MediaType.APPLICATION_JSON)
                .body(body).retrieve().toBodilessEntity();
    }

    private <T> T call(Supplier<T> request) {
        try {
            T response = request.get();
            if (response == null) {
                throw ApiException.unavailable();
            }
            return response;
        } catch (RestClientResponseException exception) {
            if (exception.getStatusCode().is4xxClientError()) {
                String code = "UPSTREAM_ERROR";
                String message = "Upstream rejected request";
                try {
                    JsonNode error = mapper.readTree(exception.getResponseBodyAsByteArray());
                    if (error.hasNonNull("code")) {
                        code = error.get("code").asText();
                    }
                    if (error.hasNonNull("message")) {
                        message = error.get("message").asText();
                    }
                } catch (Exception ignored) {
                    // Never expose an unparsed upstream response body.
                }
                throw new ApiException(exception.getStatusCode().value(), code, message);
            }
            throw ApiException.unavailable();
        } catch (RestClientException exception) {
            throw ApiException.unavailable();
        }
    }
}
