package by.bankagent.admin;

import by.bankagent.admin.journal.AuditServiceClient;
import by.bankagent.admin.models.AgentModelsClient;
import by.bankagent.admin.trace.AgentTurnClient;
import by.bankagent.platform.http.RestClientFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Clients of the services behind the admin facade; addresses and timeouts are {@code platform.http.clients.*}. */
@Configuration(proxyBeanMethods = false)
class InternalClientsConfiguration {

    @Bean
    AuditServiceClient auditServiceClient(RestClientFactory factory) {
        return factory.internalClient("audit-service", AuditServiceClient.class);
    }

    @Bean
    AgentTurnClient agentTurnClient(RestClientFactory factory) {
        return factory.internalClient("agent-processor", AgentTurnClient.class);
    }

    @Bean
    AgentModelsClient agentModelsClient(RestClientFactory factory) {
        return factory.internalClient("agent-processor", AgentModelsClient.class);
    }
}
