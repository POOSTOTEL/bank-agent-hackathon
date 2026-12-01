package by.bankagent.mock.document;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "bank-mock.execution.scheduling-enabled", havingValue = "true")
class ExecutionScheduleConfiguration {

    private final PaymentExecutor executor;

    ExecutionScheduleConfiguration(PaymentExecutor executor) {
        this.executor = executor;
    }

    @Scheduled(fixedDelayString = "${bank-mock.execution.poll-interval}")
    void executeAcceptedDocuments() {
        executor.executeDue();
    }
}
