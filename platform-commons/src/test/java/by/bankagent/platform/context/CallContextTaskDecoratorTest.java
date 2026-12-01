package by.bankagent.platform.context;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.context.i18n.LocaleContextHolder;

class CallContextTaskDecoratorTest {

    private static final long TIMEOUT_SECONDS = 5;

    private final CallContextTaskDecorator decorator = new CallContextTaskDecorator();
    private ExecutorService worker;

    @BeforeEach
    void startWorker() {
        worker = Executors.newSingleThreadExecutor();
    }

    @AfterEach
    void stopWorker() {
        worker.shutdownNow();
        MDC.clear();
        LocaleContextHolder.resetLocaleContext();
    }

    @Test
    void carriesCallContextAndLanguageToTheWorkerThread() throws Exception {
        CallContext.bindClient(2000000020L, 30700047L);
        CallContext.bindChat("chat-17");
        LocaleContextHolder.setLocale(Locale.ENGLISH);
        Seen seen = new Seen();

        worker.submit(decorator.decorate(seen::capture)).get(TIMEOUT_SECONDS, TimeUnit.SECONDS);

        assertThat(seen.clientId).contains(2000000020L);
        assertThat(seen.chatId).contains("chat-17");
        assertThat(seen.locale).isEqualTo(Locale.ENGLISH);
    }

    @Test
    void takesTheContextAtTheMomentOfDecoration() throws Exception {
        CallContext.bindChat("chat-17");
        Seen seen = new Seen();
        Runnable decorated = decorator.decorate(seen::capture);
        CallContext.bindChat("chat-18");

        worker.submit(decorated).get(TIMEOUT_SECONDS, TimeUnit.SECONDS);

        assertThat(seen.chatId).contains("chat-17");
    }

    @Test
    void restoresTheWorkerThreadAfterTheTask() throws Exception {
        CallContext.bindChat("chat-17");
        LocaleContextHolder.setLocale(Locale.ENGLISH);
        worker.submit(decorator.decorate(() -> { })).get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        Seen afterwards = new Seen();

        worker.submit(afterwards::capture).get(TIMEOUT_SECONDS, TimeUnit.SECONDS);

        assertThat(afterwards.chatId).isEmpty();
        assertThat(afterwards.localeContextPresent).isFalse();
    }

    @Test
    void restoresTheWorkerThreadWhenTheTaskFails() throws Exception {
        CallContext.bindChat("chat-17");
        Runnable failing = decorator.decorate(() -> {
            throw new IllegalStateException("task failed");
        });
        worker.submit(() -> {
            try {
                failing.run();
            } catch (IllegalStateException expected) {
                MDC.put("failureSeen", "true");
            }
        }).get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        Seen afterwards = new Seen();

        worker.submit(afterwards::capture).get(TIMEOUT_SECONDS, TimeUnit.SECONDS);

        assertThat(afterwards.chatId).isEmpty();
        assertThat(afterwards.failureSeen).isEqualTo("true");
    }

    @Test
    void clearsTheWorkerContextWhenTheCallerHasNone() throws Exception {
        worker.submit(() -> CallContext.bindChat("chat-of-worker")).get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        Seen seen = new Seen();

        worker.submit(decorator.decorate(seen::capture)).get(TIMEOUT_SECONDS, TimeUnit.SECONDS);

        assertThat(seen.chatId).isEmpty();
    }

    private static final class Seen {

        private Optional<Long> clientId = Optional.empty();
        private Optional<String> chatId = Optional.empty();
        private Locale locale;
        private boolean localeContextPresent;
        private String failureSeen;

        private void capture() {
            clientId = CallContext.clientId();
            chatId = CallContext.chatId();
            locale = LocaleContextHolder.getLocale();
            localeContextPresent = LocaleContextHolder.getLocaleContext() != null;
            failureSeen = MDC.get("failureSeen");
        }
    }
}
