package com.dyadyastem.web.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Пароль 8–72 символа: короче — слабый, а BCrypt учитывает только первые 72 байта.
 * Совпадение пароля и подтверждения проверяет {@code AuthService}.
 */
public record RegisterRequest(
        @NotBlank @Email @Size(max = 255) String email,
        @NotNull @Size(min = 8, max = 72, message = "weak_password") String password,
        @NotNull String passwordConfirm) {

    public RegisterRequest {
        email = Emails.normalize(email);
    }
}
