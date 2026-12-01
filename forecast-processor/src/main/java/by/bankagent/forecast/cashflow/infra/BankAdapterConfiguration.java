package by.bankagent.forecast.cashflow.infra;

import by.bankagent.platform.http.RestClientFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class BankAdapterConfiguration {

    private static final String CLIENT_NAME = "bank-adapter";

    @Bean
    BankAdapterClient bankAdapterClient(RestClientFactory factory) {
        return factory.internalClient(CLIENT_NAME, BankAdapterClient.class);
    }
}
