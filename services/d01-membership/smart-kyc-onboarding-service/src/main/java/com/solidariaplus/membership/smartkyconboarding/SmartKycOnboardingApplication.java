package com.solidariaplus.membership.smartkyconboarding;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class SmartKycOnboardingApplication {

    public static void main(String[] args) {
        SpringApplication.run(SmartKycOnboardingApplication.class, args);
    }
}
