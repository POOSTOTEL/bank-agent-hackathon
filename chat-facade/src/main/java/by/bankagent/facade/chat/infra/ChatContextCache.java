package by.bankagent.facade.chat.infra;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

import by.bankagent.contracts.agent.ConversationMessage;
import by.bankagent.facade.FacadeProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Hot context of a chat in Redis: the list {@code chat:{chatId}:context} of its latest messages.
 * The cache is optional: when Redis fails, every operation reports a miss and Redis is left alone
 * for a short while so that requests do not wait for its timeout one after another.
 */
@Component
public class ChatContextCache {

    private static final Logger log = LoggerFactory.getLogger(ChatContextCache.class);

    private static final Duration PAUSE_AFTER_FAILURE = Duration.ofSeconds(10);

    private final StringRedisTemplate redis;
    private final JsonMapper json;
    private final Clock clock;
    private final int size;
    private final Duration ttl;

    private volatile Instant pausedUntil = Instant.MIN;

    public ChatContextCache(StringRedisTemplate redis, JsonMapper json, Clock clock, FacadeProperties properties) {
        this.redis = redis;
        this.json = json;
        this.clock = clock;
        this.size = properties.context().size();
        this.ttl = properties.context().ttl();
    }

    /** The cached context in chronological order; empty when it is not cached or Redis is unavailable. */
    public Optional<List<ConversationMessage>> read(UUID chatId) {
        return attempt(() -> {
            List<String> entries = redis.opsForList().range(key(chatId), 0, -1);
            if (entries == null || entries.isEmpty()) {
                return Optional.<List<ConversationMessage>>empty();
            }
            return parse(chatId, entries);
        }).flatMap(found -> found);
    }

    /** Caches the context read from the database. An empty context is not cached: Redis has no empty list. */
    public void put(UUID chatId, List<ConversationMessage> messages) {
        if (messages.isEmpty()) {
            return;
        }
        String key = key(chatId);
        attempt(() -> {
            redis.delete(key);
            redis.opsForList().rightPushAll(key, messages.stream().map(json::writeValueAsString).toList());
            redis.expire(key, ttl);
            return true;
        });
    }

    /**
     * Adds a message to a cached context. A context that is not cached stays that way, so that the
     * next read rebuilds it from the database instead of seeing this message alone.
     */
    public void append(UUID chatId, ConversationMessage message) {
        String key = key(chatId);
        attempt(() -> {
            Long length = redis.opsForList().rightPushIfPresent(key, json.writeValueAsString(message));
            if (length != null && length > 0) {
                redis.opsForList().trim(key, -size, -1);
                redis.expire(key, ttl);
            }
            return true;
        });
    }

    private Optional<List<ConversationMessage>> parse(UUID chatId, List<String> entries) {
        try {
            return Optional.of(entries.stream().map(entry -> json.readValue(entry, ConversationMessage.class)).toList());
        } catch (JacksonException unreadable) {
            log.warn("Cached context of chat {} is unreadable and is dropped", chatId, unreadable);
            redis.delete(key(chatId));
            return Optional.empty();
        }
    }

    private <T> Optional<T> attempt(Supplier<T> operation) {
        if (clock.instant().isBefore(pausedUntil)) {
            return Optional.empty();
        }
        try {
            return Optional.of(operation.get());
        } catch (DataAccessException unavailable) {
            pausedUntil = clock.instant().plus(PAUSE_AFTER_FAILURE);
            log.warn("Redis is unavailable, the chat context is read from the database for the next {} s",
                    PAUSE_AFTER_FAILURE.toSeconds(), unavailable);
            return Optional.empty();
        }
    }

    private static String key(UUID chatId) {
        return "chat:" + chatId + ":context";
    }
}
