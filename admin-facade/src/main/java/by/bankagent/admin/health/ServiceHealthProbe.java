package by.bankagent.admin.health;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import by.bankagent.admin.AdminProperties;
import by.bankagent.platform.error.ApiException;
import by.bankagent.platform.http.RestClientFactory;
import by.bankagent.platform.http.TransportErrorCodes;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Asks every configured service for its health; a service that fails or is slow is reported as down. */
@Component
public class ServiceHealthProbe {

    private static final Logger log = LoggerFactory.getLogger(ServiceHealthProbe.class);
    private static final String CLIENT_NAME = "service-health";

    private final Map<String, URI> services;
    private final RestClient client;

    ServiceHealthProbe(AdminProperties properties, RestClientFactory factory) {
        this.services = properties.services();
        this.client = factory.externalSystem(CLIENT_NAME, TransportErrorCodes.DEPENDENCY).build();
    }

    public List<ServiceHealth> check() {
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<ServiceHealth>> checks = services.entrySet().stream()
                    .map(service -> executor.submit(() -> check(service.getKey(), service.getValue())))
                    .toList();
            return checks.stream().map(ServiceHealthProbe::resultOf).toList();
        }
    }

    private ServiceHealth check(String service, URI healthUrl) {
        // Monotonic clock: the latency is a difference of two readings, not a moment in time.
        long started = System.nanoTime();
        HealthState state = stateOf(service, healthUrl);
        return new ServiceHealth(service, state, Duration.ofNanos(System.nanoTime() - started).toMillis());
    }

    private HealthState stateOf(String service, URI healthUrl) {
        try {
            boolean healthy = client.get().uri(healthUrl)
                    .exchange((request, response) -> response.getStatusCode().is2xxSuccessful());
            return healthy ? HealthState.UP : HealthState.DOWN;
        } catch (ApiException | RestClientException failure) {
            log.warn("Health check of {} failed: {}", service, failure.getMessage());
            return HealthState.DOWN;
        }
    }

    private static ServiceHealth resultOf(Future<ServiceHealth> check) {
        try {
            return check.get();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for health checks", interrupted);
        } catch (ExecutionException failure) {
            throw new IllegalStateException("Health check crashed", failure.getCause());
        }
    }
}
