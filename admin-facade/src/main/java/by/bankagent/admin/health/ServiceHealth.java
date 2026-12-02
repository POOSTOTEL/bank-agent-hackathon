package by.bankagent.admin.health;

/**
 * @param latencyMs time until the service answered, or until the check gave up
 */
public record ServiceHealth(String service, HealthState state, long latencyMs) {
}
