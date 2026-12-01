package by.bankagent.audit.journal;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.SchedulingConfigurer;
import org.springframework.scheduling.config.ScheduledTaskRegistrar;

/** The first run happens right after startup, the following ones after every interval. */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
class JournalScheduleConfiguration implements SchedulingConfigurer {

    private final JournalPartitions partitions;
    private final JournalProperties properties;

    JournalScheduleConfiguration(JournalPartitions partitions, JournalProperties properties) {
        this.partitions = partitions;
        this.properties = properties;
    }

    @Override
    public void configureTasks(ScheduledTaskRegistrar registrar) {
        registrar.addFixedDelayTask(partitions::createCurrentAndNext, properties.partitionCheckInterval());
    }
}
