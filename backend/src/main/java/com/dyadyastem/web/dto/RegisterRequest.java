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
        @NotBlank(message = "required") @Email(message = "invalid_email") @Size(max = 255, message = "too_long") String email,
        @NotNull(message = "required") @Size(min = 8, max = 72, message = "weak_password") String password,
        @NotNull(message = "required") String passwordConfirm) {

    public RegisterRequest {
        email = Emails.normalize(email);
    }
}
