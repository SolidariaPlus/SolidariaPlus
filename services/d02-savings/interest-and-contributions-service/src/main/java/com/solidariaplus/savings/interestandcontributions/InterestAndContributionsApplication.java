package com.solidariaplus.savings.interestandcontributions;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.ConfigurableApplicationContext;

@SpringBootApplication
public class InterestAndContributionsApplication {

    public static void main(String[] args) {
        ConfigurableApplicationContext context = SpringApplication.run(InterestAndContributionsApplication.class, args);
        // A CronJob pod ends with the result of its job; the gRPC server would keep it alive
        if (context.getEnvironment().getProperty("spring.batch.job.enabled", Boolean.class, false)) {
            System.exit(SpringApplication.exit(context));
        }
    }
}
