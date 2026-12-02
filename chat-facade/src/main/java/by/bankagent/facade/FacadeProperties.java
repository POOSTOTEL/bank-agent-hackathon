package by.bankagent.facade;

import java.time.Duration;
import java.time.Period;
import java.time.ZoneId;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;
import org.springframework.validation.annotation.Validated;

/**
 * Settings of the facade: {@code chat-facade.*}.
 *
 * @param sessionTokenSecret key the session tokens are signed with
 * @param demoClientIds      clients offered on the demo sign-in screen
 * @param demoUserId         bank user every session acts as; the bank receives it as creator and signer
 * @param maxAudioSize       largest voice recording accepted
 * @param bankZone           time zone of the bank, defines "today" for date filters
 * @param occupancy          who may sign in as which demo client at the same time
 */
@Validated
@ConfigurationProperties("chat-facade")
public record FacadeProperties(
        @NotBlank String sessionTokenSecret,
        @NotEmpty List<Long> demoClientIds,
        @NotNull Long demoUserId,
        @NotNull Duration sessionTtl,
        @NotNull @Valid Context context,
        @NotNull DataSize maxAudioSize,
        @NotNull @Valid Overview overview,
        @NotNull ZoneId bankZone,
        @NotNull @Valid Occupancy occupancy) {

    public FacadeProperties {
        demoClientIds = demoClientIds == null ? List.of() : List.copyOf(demoClientIds);
    }

    /**
     * Hot context of a chat kept in Redis.
     *
     * @param size how many latest messages are kept and sent to the agent as history
     * @param ttl  lifetime of the cached context since its last update
     */
    public record Context(@Min(1) int size, @NotNull Duration ttl) {
    }

    /**
     * @param recentPaymentsLimit  how many latest payments the side panel shows
     * @param recentPaymentsPeriod how far back the payments are requested from the bank
     */
    public record Overview(@Min(1) int recentPaymentsLimit, @NotNull Period recentPaymentsPeriod) {
    }

    /**
     * @param idleTimeout how long after its last request a session stops occupying its client
     * @param maxSessions how many sessions may be active at once
     */
    public record Occupancy(@NotNull Duration idleTimeout, @Min(1) int maxSessions) {
    }
}
