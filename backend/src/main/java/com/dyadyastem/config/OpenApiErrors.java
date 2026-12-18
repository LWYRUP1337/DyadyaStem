package com.dyadyastem.config;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.dyadyastem.domain.StemType;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.PathItem.HttpMethod;
import io.swagger.v3.oas.models.examples.Example;
import io.swagger.v3.oas.models.headers.Header;
import io.swagger.v3.oas.models.media.ComposedSchema;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;

@Configuration
class OpenApiErrors {

    @Bean
    OpenApiCustomizer apiResponses() {
        return api -> {
            api.getComponents().addSchemas("ApiError", new ObjectSchema()
                    .addProperty("detail", new StringSchema()).addRequiredItem("detail"));
            api.getComponents().addResponses("AuthRateLimited", authRateLimited());
            api.getPaths().forEach((path, item) -> item.readOperationsMap()
                    .forEach((method, operation) -> documentErrors(path, method, operation)));
            documentUploadSchema(api);
            documentRequestSchemas(api);
            documentHealth(api);
        };
    }

    private static void documentErrors(String path, HttpMethod method, Operation operation) {
        boolean auth = path.startsWith("/auth/");
        boolean projects = path.equals("/projects") || path.startsWith("/projects/");
        if (!auth && !projects && !path.equals("/export")) {
            return;
        }

        ApiResponses responses = operation.getResponses();
        if (operation.getSecurity() == null || !operation.getSecurity().isEmpty()) {
            addError(responses, "401", "Authentication required or invalid credentials", "unauthorized");
            addError(responses, "403", "Forbidden", "forbidden");
        }

        if (auth) {
            responses.addApiResponse("429", new ApiResponse().$ref("#/components/responses/AuthRateLimited"));
            if (path.equals("/auth/login")) {
                addError(responses, "401", "Invalid credentials", "invalid_credentials");
            }
            if (path.equals("/auth/register")) {
                addError(responses, "409", "Email already registered", "email_taken");
            }
            if (path.equals("/auth/me")) {
                responses.addApiResponse("401", error("Authentication required or user unavailable", "unauthorized"));
            }
        }

        if (operation.getRequestBody() != null) {
            addError(responses, "422", "Invalid request body or fields", "validation_error");
            addError(responses, "415", "Unsupported media type", "unsupported_media_type");
        }
        if (projects && path.contains("{id}")) {
            addError(responses, "404", "Project or fragment not found", "not_found");
            addError(responses, "422", "Invalid path parameter or request fields", "id: invalid_value");
        }
        if (path.equals("/projects") && method == HttpMethod.POST) {
            addError(responses, "400", "Invalid MP3 or empty media file", "invalid_mp3");
            addError(responses, "413", "Upload or track exceeds a limit", "file_too_large");
            responses.addApiResponse("409", new ApiResponse().description("Duplicate project or processing limit reached")
                    .content(json(new MediaType().schema(new ComposedSchema()
                            .addAnyOfItem(schema("ApiError"))
                            .addAnyOfItem(schema("DuplicateProjectResponse")))
                            .example(Map.of("detail", "duplicate_project",
                                    "id", "47d19b3a-837b-4fe0-96f5-2fa6e2dd7f59", "status", "processing")))));
        }
        if (path.equals("/projects/{id}/retry")) {
            responses.addApiResponse("409", new ApiResponse()
                    .description("Project is not in error or processing limit reached")
                    .content(json(new MediaType().schema(schema("ApiError"))
                            .addExamples("not_in_error", new Example().value(Map.of("detail", "not_in_error")))
                            .addExamples("too_many_processing",
                                    new Example().value(Map.of("detail", "too_many_processing"))))));
        }
        addError(responses, "500", "Internal server error", "internal_error");
    }

    private static void documentUploadSchema(OpenAPI api) {
        var body = api.getPaths().get("/projects").getPost().getRequestBody();
        body.setRequired(true);
        Schema<?> upload = body.getContent().get("multipart/form-data").getSchema();
        upload.setRequired(List.of("model", "name"));
        upload.setDescription("Provide one file or direct HTTP(S) URL. Supported formats: MP3, WAV, FLAC, M4A, OGG, and MP4 with audio.");
        upload.setOneOf(List.of(new Schema<>().addRequiredItem("file"),
                new Schema<>().addRequiredItem("source_url")));
        upload.getProperties().get("name").setMinLength(1);
        Schema<?> sourceUrl = upload.getProperties().get("source_url");
        sourceUrl.setFormat("uri");
        sourceUrl.setMaxLength(2048);
        sourceUrl.setDescription("Direct HTTP(S) media file URL, downloaded by the worker. YouTube and Spotify pages are unsupported.");
    }

    private static void documentRequestSchemas(OpenAPI api) {
        var schemas = api.getComponents().getSchemas();
        Schema<?> projectRename = schemas.get("ProjectRenameRequest");
        projectRename.getProperties().get("name").setMinLength(1);
        Schema<?> state = schemas.get("StatePatchRequest");
        state.addRequiredItem("active_fragment_id");
        for (String field : List.of("active_fragment_id", "loop_start", "loop_end", "stem_volumes", "speed_ramp_config")) {
            allowNull(state, field);
        }
        positiveTempo(state);

        Schema<?> fragment = schemas.get("FragmentCreateRequest");
        fragment.getProperties().get("name").setMinLength(1);
        fragment.getProperties().get("loop_start").setMinimum(BigDecimal.ZERO);
        positiveTempo(fragment);
        allowNull(fragment, "stem_volumes");
        allowNull(fragment, "speed_ramp_config");
        Schema<?> rename = schemas.get("FragmentRenameRequest");
        rename.getProperties().get("name").setMinLength(1);
    }

    private static void positiveTempo(Schema<?> request) {
        Schema<?> tempo = request.getProperties().get("tempo_ratio");
        tempo.setMinimum(null);
        tempo.setExclusiveMinimumValue(BigDecimal.ZERO);
    }

    private static void allowNull(Schema<?> request, String field) {
        Schema<?> original = request.getProperties().get(field);
        if (field.equals("stem_volumes")) {
            var stemNames = new StringSchema();
            stemNames.setEnum(Arrays.stream(StemType.values()).map(StemType::code).toList());
            original.setPropertyNames(stemNames);
        }
        Schema<Object> nullSchema = new Schema<>();
        nullSchema.addType("null");
        request.addProperty(field, new ComposedSchema().addAnyOfItem(original).addAnyOfItem(nullSchema));
    }

    private static ApiResponse authRateLimited() {
        return error("Authentication request limit exceeded", "rate_limited")
                .addHeaderObject("Retry-After", new Header().description("Whole seconds until another request may be sent")
                        .schema(new IntegerSchema().minimum(BigDecimal.ONE)).example(60));
    }

    private static void documentHealth(OpenAPI api) {
        var shape = new ObjectSchema().addProperty("status", new StringSchema()).addRequiredItem("status");
        ApiResponses responses = new ApiResponses()
                .addApiResponse("200", new ApiResponse().description("Health status")
                        .content(json(new MediaType().schema(shape).example(Map.of("status", "UP")))))
                .addApiResponse("503", new ApiResponse().description("Service unavailable")
                        .content(json(new MediaType().schema(shape).example(Map.of("status", "DOWN")))));
        api.getPaths().addPathItem("/health", new PathItem().get(new Operation()
                .operationId("health").addTagsItem("system").summary("Get backend health")
                .security(List.of()).responses(responses)));
    }

    private static void addError(ApiResponses responses, String status, String description, String detail) {
        responses.putIfAbsent(status, error(description, detail));
    }

    private static ApiResponse error(String description, String detail) {
        return new ApiResponse().description(description)
                .content(json(new MediaType().schema(schema("ApiError")).example(Map.of("detail", detail))));
    }

    private static Content json(MediaType media) {
        return new Content().addMediaType("application/json", media);
    }

    private static Schema<?> schema(String name) {
        return new Schema<>().$ref("#/components/schemas/" + name);
    }
}
