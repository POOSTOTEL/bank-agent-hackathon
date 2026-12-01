package by.bankagent.mock;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class BankMockApplication {

    public static void main(String[] args) {
        SpringApplication.run(BankMockApplication.class, args);
    }
}
