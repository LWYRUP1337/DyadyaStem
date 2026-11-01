package com.dyadyastem.service;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.dyadyastem.domain.User;
import com.dyadyastem.repository.UserRepository;
import com.dyadyastem.security.TokenService;
import com.dyadyastem.web.dto.AuthResponse;
import com.dyadyastem.web.dto.LoginRequest;
import com.dyadyastem.web.dto.RegisterRequest;
import com.dyadyastem.web.dto.UserResponse;

/** Регистрация и вход (БЭК-2.1). Email сюда приходит уже нормализованным (см. DTO). */
@Service
public class AuthService {

    /** BCrypt молча обрезает пароль после 72 байт, а Spring Security 7 на таком пароле бросает исключение. */
    private static final int BCRYPT_MAX_BYTES = 72;

    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final TokenService tokens;

    public AuthService(UserRepository users, PasswordEncoder passwords, TokenService tokens) {
        this.users = users;
        this.passwords = passwords;
        this.tokens = tokens;
    }

    @Transactional(readOnly = true)
    public boolean exists(String email) {
        return users.existsByEmail(email);
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        if (!request.password().equals(request.passwordConfirm())) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "password_confirm: passwords_mismatch");
        }
        // @Size считает символы, а кириллица в UTF-8 — 2 байта на символ
        if (tooLongForBcrypt(request.password())) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "password: weak_password");
        }
        if (users.existsByEmail(request.email())) {
            throw emailTaken();
        }
        User user;
        try {
            user = users.saveAndFlush(new User(request.email(), passwords.encode(request.password())));
        } catch (DataIntegrityViolationException e) {
            // два одновременных запроса с одним email: existsByEmail прошёл у обоих, сработал unique в БД
            throw emailTaken();
        }
        return response(user);
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        User user = users.findByEmail(request.email())
                .filter(u -> !tooLongForBcrypt(request.password()))
                .filter(u -> passwords.matches(request.password(), u.getPasswordHash()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "invalid_credentials"));
        return response(user);
    }

    /** Токен валиден, а пользователя уже нет — для клиента это тот же 401, что и просроченный токен. */
    @Transactional(readOnly = true)
    public UserResponse me(UUID userId) {
        return users.findById(userId)
                .map(UserResponse::of)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "unauthorized"));
    }

    private AuthResponse response(User user) {
        return new AuthResponse(tokens.issue(user.getId()), UserResponse.of(user));
    }

    private static boolean tooLongForBcrypt(String password) {
        return password.getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_BYTES;
    }

    private static ResponseStatusException emailTaken() {
        return new ResponseStatusException(HttpStatus.CONFLICT, "email_taken");
    }
}
