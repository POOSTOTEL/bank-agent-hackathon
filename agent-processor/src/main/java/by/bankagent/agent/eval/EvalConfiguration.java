package by.bankagent.agent.eval;

import by.bankagent.agent.config.AgentProperties;
import by.bankagent.platform.context.CallContextTaskDecorator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * Threads of model comparison. Runs are executed one at a time, so a queued run really waits; the
 * scenarios of a run share a small pool that bounds the load on the model provider.
 */
@Configuration(proxyBeanMethods = false)
class EvalConfiguration {

    static final String RUN_EXECUTOR = "evalRunExecutor";
    static final String SCENARIO_EXECUTOR = "evalScenarioExecutor";

    @Bean(RUN_EXECUTOR)
    ThreadPoolTaskExecutor evalRunExecutor() {
        return executor(1, "eval-run-");
    }

    @Bean(SCENARIO_EXECUTOR)
    ThreadPoolTaskExecutor evalScenarioExecutor(AgentProperties properties) {
        return executor(properties.eval().parallelism(), "eval-scenario-");
    }

    private static ThreadPoolTaskExecutor executor(int threads, String threadNamePrefix) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(threads);
        executor.setMaxPoolSize(threads);
        executor.setThreadNamePrefix(threadNamePrefix);
        executor.setTaskDecorator(new CallContextTaskDecorator());
        return executor;
    }
}
