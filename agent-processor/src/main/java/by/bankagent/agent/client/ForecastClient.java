package by.bankagent.agent.client;

import by.bankagent.contracts.forecast.ForecastProcessorApi;
import by.bankagent.contracts.forecast.ForecastRequest;
import by.bankagent.contracts.forecast.ForecastResponse;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PostExchange;

@HttpExchange
public interface ForecastClient {

    @PostExchange(ForecastProcessorApi.FORECASTS)
    ForecastResponse forecast(@PathVariable long clientId, @RequestBody ForecastRequest request);
}
