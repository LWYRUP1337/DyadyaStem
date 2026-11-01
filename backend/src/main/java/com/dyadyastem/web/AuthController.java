package com.dyadyastem.web;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.dyadyastem.security.TokenService;
import com.dyadyastem.service.AuthService;
import com.dyadyastem.web.dto.AuthResponse;
import com.dyadyastem.web.dto.EmailCheckRequest;
import com.dyadyastem.web.dto.EmailCheckResponse;
import com.dyadyastem.web.dto.LoginRequest;
import com.dyadyastem.web.dto.RegisterRequest;
import com.dyadyastem.web.dto.UserResponse;

import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/** Эндпоинты аутентификации (контракт, раздел «Аутентификация»). */
@Tag(name = "auth")
@RestController
@RequestMapping("/auth")
public class AuthController {

    private final AuthService auth;

    public AuthController(AuthService auth) {
        this.auth = auth;
    }

    /** Первый шаг экрана входа: по ответу фронт показывает форму входа или регистрации (ФТ-1). */
    @SecurityRequirements
    @PostMapping("/email/check")
    public EmailCheckResponse checkEmail(@Valid @RequestBody EmailCheckRequest request) {
        return new EmailCheckResponse(auth.exists(request.email()));
    }

    @SecurityRequirements
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse register(@Valid @RequestBody RegisterRequest request) {
        return auth.register(request);
    }

    @SecurityRequirements
    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request) {
        return auth.login(request);
    }

    /** Серверного blacklist в MVP нет: токен просто удаляется на клиенте. Эндпоинт — для симметрии API. */
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout() {
    }

    @GetMapping("/me")
    public UserResponse me(@AuthenticationPrincipal Jwt jwt) {
        return auth.me(TokenService.userId(jwt));
    }
}
