package by.bankagent.retrieval;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class RetrievalProcessorApplication {

    public static void main(String[] args) {
        SpringApplication.run(RetrievalProcessorApplication.class, args);
    }
}
