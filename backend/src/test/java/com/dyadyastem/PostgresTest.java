package com.dyadyastem;

import java.io.IOException;
import java.io.UncheckedIOException;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;

@SpringBootTest(properties = {
        "POSTGRES_DB=postgres",
        "POSTGRES_USER=postgres",
        "POSTGRES_PASSWORD=postgres",
        "JWT_SECRET=test-secret-test-secret-test-secret",
        "JWT_EXPIRE_DAYS=7",
        "FRONTEND_ORIGIN=http://localhost:5173",
        "S3_PUBLIC_ENDPOINT=http://localhost:3900",
        "S3_ACCESS_KEY=test",
        "S3_SECRET_KEY=test",
        "S3_BUCKET=test",
        "MAX_UPLOAD_MB=25",
        "MAX_DURATION_SEC=600",
        "management.health.redis.enabled=false"
})
public abstract class PostgresTest {

    private static final EmbeddedPostgres POSTGRES = start();

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> POSTGRES.getJdbcUrl("postgres", "postgres"));
    }

    private static EmbeddedPostgres start() {
        try {
            return EmbeddedPostgres.start();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
