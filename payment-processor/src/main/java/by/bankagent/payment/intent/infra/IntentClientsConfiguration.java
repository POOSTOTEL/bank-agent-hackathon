package by.bankagent.payment.intent.infra;

import by.bankagent.platform.http.RestClientFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class IntentClientsConfiguration {

    private static final String BANK_ADAPTER = "bank-adapter";

    @Bean
    BankAdapterClient bankAdapterClient(RestClientFactory clients) {
        return clients.internalClient(BANK_ADAPTER, BankAdapterClient.class);
    }

    @Bean
    SignatureClient signatureClient(RestClientFactory clients) {
        return clients.internalClient(BANK_ADAPTER, SignatureClient.class);
    }
}
