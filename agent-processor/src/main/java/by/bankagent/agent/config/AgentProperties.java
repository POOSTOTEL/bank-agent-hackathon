package by.bankagent.agent.config;

import java.time.Duration;
import java.time.ZoneId;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param maxSteps    model steps allowed in one turn
 * @param turnTimeout time allowed for one turn; every model and tool call is cut when it runs out
 * @param bankZone    time zone of the bank: "today" for the model and the reference scenarios
 * @param stateTtl    lifetime of the dialog state in Redis
 */
@ConfigurationProperties("agent")
public record AgentProperties(int maxSteps, Duration turnTimeout, ZoneId bankZone, Duration stateTtl, Eval eval) {

    /**
     * @param parallelism reference scenarios evaluated at the same time
     */
    public record Eval(int parallelism) {
    }
}
