package by.bankagent.facade;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class ChatFacadeApplication {

    public static void main(String[] args) {
        SpringApplication.run(ChatFacadeApplication.class, args);
    }
}
