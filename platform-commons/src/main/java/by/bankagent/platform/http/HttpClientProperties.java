package by.bankagent.platform.http;

import java.time.Duration;
import java.util.Map;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Outgoing HTTP clients of a service, by name: {@code platform.http.clients.<name>.*}.
 *
 * @param clients null when the service calls nobody
 */
@ConfigurationProperties("platform.http")
public record HttpClientProperties(@Nullable Map<String, Client> clients) {

    /**
     * All three settings are mandatory: a client without timeouts is not created.
     *
     * @param baseUrl        for example {@code http://bank-adapter:8086}
     * @param connectTimeout time to establish the connection
     * @param readTimeout    time to wait for the response
     */
    public record Client(@Nullable String baseUrl, @Nullable Duration connectTimeout, @Nullable Duration readTimeout) {
    }
}
