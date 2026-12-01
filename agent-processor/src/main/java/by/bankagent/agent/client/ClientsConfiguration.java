package by.bankagent.agent.client;

import by.bankagent.platform.http.RestClientFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Outgoing clients; names match {@code platform.http.clients.*} in {@code application.yml}. */
@Configuration(proxyBeanMethods = false)
class ClientsConfiguration {

    @Bean
    LlmServiceClient llmServiceClient(RestClientFactory factory) {
        return factory.internalClient("llm-service", LlmServiceClient.class);
    }

    @Bean
    RetrievalClient retrievalClient(RestClientFactory factory) {
        return factory.internalClient("retrieval-processor", RetrievalClient.class);
    }

    @Bean
    PaymentClient paymentClient(RestClientFactory factory) {
        return factory.internalClient("payment-processor", PaymentClient.class);
    }

    @Bean
    ForecastClient forecastClient(RestClientFactory factory) {
        return factory.internalClient("forecast-processor", ForecastClient.class);
    }

    @Bean
    BankAdapterClient bankAdapterClient(RestClientFactory factory) {
        return factory.internalClient("bank-adapter", BankAdapterClient.class);
    }
}
