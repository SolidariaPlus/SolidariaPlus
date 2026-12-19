package com.solidaria.savings;

import com.solidariaplus.security.SolidariaSecurityAutoConfiguration;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;

@SpringBootApplication
@Import(SolidariaSecurityAutoConfiguration.class)
public class CoreSavingsApplication {

    public static void main(String[] args) {
        SpringApplication.run(CoreSavingsApplication.class, args);
    }
}
