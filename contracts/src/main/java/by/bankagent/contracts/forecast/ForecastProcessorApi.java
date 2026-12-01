package by.bankagent.contracts.forecast;

/** Paths of the internal API of {@code forecast-processor}. */
public final class ForecastProcessorApi {

    public static final String BASE_PATH = "/internal/v1";

    /** POST {@link ForecastRequest}: {@link ForecastResponse}. */
    public static final String FORECASTS = BASE_PATH + "/clients/{clientId}/forecasts";

    private ForecastProcessorApi() {
    }
}
