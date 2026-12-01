package by.bankagent.bankadapter;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class BankAdapterApplication {

    public static void main(String[] args) {
        SpringApplication.run(BankAdapterApplication.class, args);
    }
}
