package by.bankagent.admin;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class AdminFacadeApplication {

    public static void main(String[] args) {
        SpringApplication.run(AdminFacadeApplication.class, args);
    }
}
