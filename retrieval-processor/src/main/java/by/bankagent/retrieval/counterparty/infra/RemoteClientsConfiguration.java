package by.bankagent.retrieval.counterparty.infra;

import by.bankagent.platform.http.RestClientFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class RemoteClientsConfiguration {

    @Bean
    BankAdapterClient bankAdapterClient(RestClientFactory clients) {
        return clients.internalClient("bank-adapter", BankAdapterClient.class);
    }

    @Bean
    LlmServiceClient llmServiceClient(RestClientFactory clients) {
        return clients.internalClient("llm-service", LlmServiceClient.class);
    }
}
