package com.dyadyastem;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * Выгрузка OpenAPI в {@code docs/openapi.json} (ТЗ, раздел 1.8: в конце каждого спринта).
 * Обычным {@code ./mvnw test} не запускается, только явно:
 * <pre>./mvnw test -Dtest=OpenApiExport -Dopenapi.out=../docs/openapi.json</pre>
 */
@AutoConfigureMockMvc
@EnabledIfSystemProperty(named = "openapi.out", matches = ".+")
class OpenApiExport extends PostgresTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    JsonMapper json;

    @Test
    void export() throws Exception {
        // порт 8000, чтобы в servers был адрес API из ТЗ (http://localhost:8000), а не http://localhost
        String spec = mvc.perform(get("/openapi.json").with(r -> {
                    r.setServerPort(8000);
                    return r;
                }))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        String pretty = json.rebuild().enable(SerializationFeature.INDENT_OUTPUT).build()
                .writeValueAsString(json.readTree(spec));
        Files.writeString(Path.of(System.getProperty("openapi.out")), pretty + System.lineSeparator());
    }
}
