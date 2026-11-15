package com.dyadyastem.web.dto;

import java.util.UUID;

import com.dyadyastem.domain.User;

public record UserResponse(UUID id, String email) {

    public static UserResponse of(User user) {
        return new UserResponse(user.getId(), user.getEmail());
    }
}
