package com.dyadyastem.security;

import java.time.Instant;
import java.util.UUID;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import com.dyadyastem.config.AppProperties;

/**
 * Выпуск access-токена: JWT HS256 на {@code JWT_EXPIRE_DAYS} дней, в {@code sub} — id пользователя.
 * Refresh-токенов в MVP нет (контракт, «Технические решения», п. 3).
 */
@Service
public class TokenService {

    private final JwtEncoder encoder;
    private final AppProperties.Jwt config;

    public TokenService(JwtEncoder encoder, AppProperties properties) {
        this.encoder = encoder;
        this.config = properties.jwt();
    }

    public String issue(UUID userId) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(userId.toString())
                .issuedAt(now)
                .expiresAt(now.plus(config.ttl()))
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    /** id текущего пользователя из проверенного токена ({@code @AuthenticationPrincipal Jwt}). */
    public static UUID userId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
