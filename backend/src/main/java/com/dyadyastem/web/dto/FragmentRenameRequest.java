package com.dyadyastem.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record FragmentRenameRequest(
        @NotBlank(message = "required") @Size(max = 50, message = "too_long") String name) {
}
