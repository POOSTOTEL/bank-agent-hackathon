package by.bankagent.payment.search.infra;

import by.bankagent.platform.http.RestClientFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class SearchClientsConfiguration {

    @Bean
    PaymentHistoryClient paymentHistoryClient(RestClientFactory clients) {
        return clients.internalClient("bank-adapter", PaymentHistoryClient.class);
    }

    @Bean
    CounterpartyResolutionClient counterpartyResolutionClient(RestClientFactory clients) {
        return clients.internalClient("retrieval-processor", CounterpartyResolutionClient.class);
    }
}
