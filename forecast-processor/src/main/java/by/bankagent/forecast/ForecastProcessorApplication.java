package by.bankagent.forecast;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class ForecastProcessorApplication {

    public static void main(String[] args) {
        SpringApplication.run(ForecastProcessorApplication.class, args);
    }
}
