package by.bankagent.agent.dialog;

import by.bankagent.agent.config.AgentProperties;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Dialog states in Redis under {@code agent:{chatId}:state}. Redis is a cache here: when it is
 * unavailable or holds an unreadable value, the state is treated as missing and the dialog goes on.
 */
@Component
class DialogStateStore {

    private static final Logger log = LoggerFactory.getLogger(DialogStateStore.class);

    private static final String KEY = "agent:%s:state";

    private final StringRedisTemplate redis;
    private final JsonMapper json;
    private final AgentProperties properties;

    DialogStateStore(StringRedisTemplate redis, JsonMapper json, AgentProperties properties) {
        this.redis = redis;
        this.json = json;
        this.properties = properties;
    }

    Optional<DialogState> find(String chatId) {
        try {
            String stored = redis.opsForValue().get(KEY.formatted(chatId));
            return stored == null ? Optional.empty() : Optional.of(json.readValue(stored, DialogState.class));
        } catch (DataAccessException | JacksonException failure) {
            log.warn("Dialog state is not readable from Redis, it will be restored from the trace", failure);
            return Optional.empty();
        }
    }

    void save(String chatId, DialogState state) {
        try {
            redis.opsForValue().set(KEY.formatted(chatId), json.writeValueAsString(state), properties.stateTtl());
        } catch (DataAccessException failure) {
            log.warn("Dialog state was not saved to Redis, the next turn will restore it from the trace", failure);
        }
    }
}
