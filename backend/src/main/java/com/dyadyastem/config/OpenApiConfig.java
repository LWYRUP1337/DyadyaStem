package com.dyadyastem.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;

import io.swagger.v3.core.jackson.ModelResolver;
import io.swagger.v3.core.util.Json;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;

/**
 * Описание API для Swagger ({@code /docs}) и {@code /openapi.json}.
 * Схема {@code bearerAuth} включает кнопку «Authorize»: туда вставляется {@code access_token} из {@code /auth/login}.
 * По умолчанию она требуется везде; у публичных эндпоинтов снимается через {@code @SecurityRequirements}.
 */
@Configuration
public class OpenApiConfig {

    public static final String BEARER = "bearerAuth";

    @Bean
    public OpenAPI openApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("ДядяStem API")
                        .version("0.1.0")
                        .description("Контракт: docs/api-contract.md"))
                .components(new Components().addSecuritySchemes(BEARER, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER));
    }

    /**
     * springdoc строит схемы своим Jackson 2 ObjectMapper и не знает про {@code spring.jackson.property-naming-strategy}.
     * Без этого в openapi.json были бы {@code durationSec}, хотя API отдаёт {@code duration_sec}.
     */
    @Bean
    public ModelResolver snakeCaseModelResolver() {
        return new ModelResolver(Json.mapper().copy().setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE));
    }
}
