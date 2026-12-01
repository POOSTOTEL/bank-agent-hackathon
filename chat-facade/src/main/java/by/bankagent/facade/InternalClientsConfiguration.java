package by.bankagent.facade;

import by.bankagent.facade.agent.AgentProcessorClient;
import by.bankagent.facade.bank.BankAdapterClient;
import by.bankagent.facade.journal.AuditServiceClient;
import by.bankagent.facade.payment.PaymentProcessorClient;
import by.bankagent.facade.speech.SpeechRecognizer;
import by.bankagent.platform.http.RestClientFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Clients of the services behind the facade; addresses and timeouts are {@code platform.http.clients.*}. */
@Configuration(proxyBeanMethods = false)
class InternalClientsConfiguration {

    @Bean
    AgentProcessorClient agentProcessorClient(RestClientFactory factory) {
        return factory.internalClient("agent-processor", AgentProcessorClient.class);
    }

    @Bean
    PaymentProcessorClient paymentProcessorClient(RestClientFactory factory) {
        return factory.internalClient("payment-processor", PaymentProcessorClient.class);
    }

    @Bean
    BankAdapterClient bankAdapterClient(RestClientFactory factory) {
        return factory.internalClient("bank-adapter", BankAdapterClient.class);
    }

    @Bean
    AuditServiceClient auditServiceClient(RestClientFactory factory) {
        return factory.internalClient("audit-service", AuditServiceClient.class);
    }

    @Bean
    SpeechRecognizer speechRecognizer(RestClientFactory factory) {
        return new SpeechRecognizer(factory.internalService("llm-service").build());
    }
}
