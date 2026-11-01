package com.dyadyastem.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;

/** Описание API для Swagger ({@code /docs}) и {@code /openapi.json}. */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI openApi() {
        return new OpenAPI().info(new Info()
                .title("ДядяStem API")
                .version("0.1.0")
                .description("Контракт: docs/api-contract.md"));
    }
}
