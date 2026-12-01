package by.bankagent.mock;

import by.bankagent.mock.common.ContractInterceptor;
import by.bankagent.mock.fault.FaultInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
class WebConfiguration implements WebMvcConfigurer {

    private final ContractInterceptor contractInterceptor;
    private final FaultInterceptor faultInterceptor;

    WebConfiguration(ContractInterceptor contractInterceptor, FaultInterceptor faultInterceptor) {
        this.contractInterceptor = contractInterceptor;
        this.faultInterceptor = faultInterceptor;
    }

    /** The contract goes first: a request the bank would not accept must not consume an injected fault. */
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(contractInterceptor);
        registry.addInterceptor(faultInterceptor);
    }
}
