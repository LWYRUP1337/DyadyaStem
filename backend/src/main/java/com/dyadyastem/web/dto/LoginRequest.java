package com.dyadyastem.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record LoginRequest(
        @NotBlank(message = "required") String email,
        @NotNull(message = "required") String password) {

    public LoginRequest {
        email = Emails.normalize(email);
    }
}
