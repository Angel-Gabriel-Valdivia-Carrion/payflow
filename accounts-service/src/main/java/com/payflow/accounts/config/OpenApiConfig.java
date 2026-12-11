package com.payflow.accounts.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI accountsOpenApi() {
        return new OpenAPI().info(new Info()
                .title("PayFlow - accounts-service")
                .version("v1")
                .description("Accounts, balances, deposits and funds holds (reserve / capture / release)."));
    }
}
