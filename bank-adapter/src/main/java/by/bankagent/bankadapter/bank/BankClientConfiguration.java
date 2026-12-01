package by.bankagent.bankadapter.bank;

import by.bankagent.platform.http.RestClientFactory;
import by.bankagent.platform.http.TransportErrorCodes;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatusCode;
import org.springframework.web.client.RestClient;

@Configuration(proxyBeanMethods = false)
class BankClientConfiguration {

    private static final String BANK_CLIENT = "bank";

    @Bean
    BankApi bankApi(RestClientFactory factory) {
        RestClient bank = factory.externalSystem(BANK_CLIENT, TransportErrorCodes.BANK)
                .defaultStatusHandler(HttpStatusCode::isError, new BankErrorBodyReader())
                .build();
        return RestClientFactory.proxy(bank, BankApi.class);
    }
}
