package com.planly.notifier.infrastructure.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnWebApplication
public class OpenApiConfig {

    @Bean
    public OpenAPI planlyOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Planly Notification Platform API")
                        .version("1.0.0")
                        .description("REST API for importing TUF+ Planly DSA schedules, tracking completion, previewing daily reminder emails, and auditing notification delivery."));
    }
}
