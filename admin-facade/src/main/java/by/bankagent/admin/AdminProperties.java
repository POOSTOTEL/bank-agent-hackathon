package by.bankagent.admin;

import java.net.URI;
import java.time.Duration;
import java.util.Map;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * @param services      full health URL of every service, by service name; the order is the order of the report
 * @param healthTimeout how long a service may take to answer a health check before it is reported as down
 */
@ConfigurationProperties("admin-facade")
@Validated
public record AdminProperties(@NotEmpty Map<String, URI> services, @NotNull Duration healthTimeout) {
}
