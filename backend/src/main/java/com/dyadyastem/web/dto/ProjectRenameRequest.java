package com.dyadyastem.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ProjectRenameRequest(
        @NotBlank(message = "required") @Size(max = 100, message = "too_long") String name) {
}
