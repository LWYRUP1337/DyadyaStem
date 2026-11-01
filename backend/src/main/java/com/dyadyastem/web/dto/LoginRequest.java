package com.dyadyastem.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record LoginRequest(@NotBlank String email, @NotNull String password) {

    public LoginRequest {
        email = Emails.normalize(email);
    }
}
