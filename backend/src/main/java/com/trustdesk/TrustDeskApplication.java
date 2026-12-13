package com.trustdesk;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableAsync;
//Application
@SpringBootApplication
@EnableAsync
@ConfigurationPropertiesScan
public class TrustDeskApplication {
    public static void main(String[] args) {
        SpringApplication.run(TrustDeskApplication.class, args);
    }
}
