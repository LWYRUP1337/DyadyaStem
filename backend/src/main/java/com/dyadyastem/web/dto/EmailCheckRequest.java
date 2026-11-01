package com.dyadyastem.web.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record EmailCheckRequest(@NotBlank @Email @Size(max = 255) String email) {

    public EmailCheckRequest {
        email = Emails.normalize(email);
    }
}
