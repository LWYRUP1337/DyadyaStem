package com.dyadyastem.config;

import java.net.URI;
import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public record AppProperties(
        List<String> corsOrigins,
        Jwt jwt,
        S3 s3,
        Limits limits,
        Queue queue,
        AuthRateLimit authRateLimit) {

    public record Jwt(String secret, Duration ttl) {
    }

    public record S3(
            URI endpoint,
            URI publicEndpoint,
            String accessKey,
            String secretKey,
            String bucket,
            String region,
            Duration presignTtl) {
    }

    public record Limits(int maxUploadMb, int maxDurationSec, int maxProcessingProjects) {
    }

    public record AuthRateLimit(int maxRequests, Duration window, int maxClients) {
    }

    public record Queue(String name) {
    }
}
