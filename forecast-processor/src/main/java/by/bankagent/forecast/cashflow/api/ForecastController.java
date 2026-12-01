package by.bankagent.forecast.cashflow.api;

import by.bankagent.contracts.forecast.ForecastProcessorApi;
import by.bankagent.contracts.forecast.ForecastRequest;
import by.bankagent.contracts.forecast.ForecastResponse;
import by.bankagent.forecast.cashflow.ForecastQuery;
import by.bankagent.forecast.cashflow.ForecastService;
import by.bankagent.forecast.cashflow.PlannedDebit;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
class ForecastController {

    private final ForecastService service;

    ForecastController(ForecastService service) {
        this.service = service;
    }

    @PostMapping(ForecastProcessorApi.FORECASTS)
    ForecastResponse forecast(@PathVariable("clientId") long clientId, @Valid @RequestBody ForecastRequest request) {
        return ForecastResponseAssembler.response(service.forecast(clientId, query(request)));
    }

    private static ForecastQuery query(ForecastRequest request) {
        return new ForecastQuery(
                request.horizonDays(),
                request.horizonDate(),
                request.account(),
                request.plannedPayments().stream()
                        .map(planned -> new PlannedDebit(
                                planned.date(), planned.amount().amount(), planned.description(), request.account()))
                        .toList());
    }
}
