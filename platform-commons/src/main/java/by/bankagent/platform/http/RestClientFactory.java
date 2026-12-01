package by.bankagent.platform.http;

import java.net.http.HttpClient;
import java.util.Map;

import by.bankagent.platform.http.HttpClientProperties.Client;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.support.RestClientAdapter;
import org.springframework.web.service.invoker.HttpServiceProxyFactory;

/**
 * Creates the outgoing HTTP clients of a service from {@code platform.http.clients.<name>}. Every
 * client has explicit timeouts, takes part in the trace and raises {@code ApiException} when the call
 * fails. Nothing is retried here: a repeated call is the explicit decision of the caller (see
 * {@code TransientRetry}).
 */
public class RestClientFactory {

    private final HttpClientProperties properties;
    private final ObjectProvider<RestClient.Builder> builders;

    public RestClientFactory(HttpClientProperties properties, ObjectProvider<RestClient.Builder> builders) {
        this.properties = properties;
        this.builders = builders;
    }

    /**
     * A declarative client of one of our services: the cross-cutting headers of the current call are
     * sent along, a ProblemDetail response is raised as {@code ApiException} with the remote code.
     *
     * @param exchangeInterface an interface annotated with {@code @HttpExchange}
     */
    public <T> T internalClient(String clientName, Class<T> exchangeInterface) {
        return proxy(internalService(clientName).build(), exchangeInterface);
    }

    /** Builder of a client of one of our services, for the calls a declarative interface cannot express. */
    public RestClient.Builder internalService(String clientName) {
        return builder(clientName, TransportErrorCodes.DEPENDENCY)
                .requestInitializer(new CallContextRequestInitializer())
                .defaultStatusHandler(HttpStatusCode::isError, new ProblemDetailErrorHandler());
    }

    /**
     * Builder of a client of a system outside our contract, such as the bank. Our internal headers are
     * not sent; mapping of error responses is left to the caller.
     *
     * @param codes codes raised when no response arrives
     */
    public RestClient.Builder externalSystem(String clientName, TransportErrorCodes codes) {
        return builder(clientName, codes);
    }

    /** Creates a declarative client over a {@link RestClient} built from one of the builders above. */
    public static <T> T proxy(RestClient restClient, Class<T> exchangeInterface) {
        return HttpServiceProxyFactory.builderFor(RestClientAdapter.create(restClient))
                .build()
                .createClient(exchangeInterface);
    }

    private RestClient.Builder builder(String clientName, TransportErrorCodes codes) {
        Client client = configured(clientName);
        // HTTP/1.1 only: by default the JDK client offers an upgrade to HTTP/2 on every plain-text connection,
        // which none of our services speaks and which breaks a streamed upload on a server that accepts it.
        ClientHttpRequestFactory requestFactory = ClientHttpRequestFactoryBuilder.jdk()
                .withHttpClientCustomizer(httpClient -> httpClient.version(HttpClient.Version.HTTP_1_1))
                .build(HttpClientSettings.defaults().withTimeouts(client.connectTimeout(), client.readTimeout()));
        return builders.getObject()
                .baseUrl(client.baseUrl())
                .requestFactory(new FailureTranslatingRequestFactory(requestFactory, codes));
    }

    private Client configured(String clientName) {
        Map<String, Client> clients = properties.clients() == null ? Map.of() : properties.clients();
        Client client = clients.get(clientName);
        if (client == null || client.baseUrl() == null || client.connectTimeout() == null
                || client.readTimeout() == null) {
            throw new IllegalStateException("HTTP client '%s' is not configured: set platform.http.clients.%s.base-url, "
                    .formatted(clientName, clientName) + "connect-timeout and read-timeout");
        }
        return client;
    }
}
