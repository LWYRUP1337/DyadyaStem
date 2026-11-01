package com.dyadyastem.web.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record EmailCheckRequest(
        @NotBlank(message = "required") @Email(message = "invalid_email") @Size(max = 255, message = "too_long") String email) {

    public EmailCheckRequest {
        email = Emails.normalize(email);
    }
}
