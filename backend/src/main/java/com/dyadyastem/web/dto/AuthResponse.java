package com.dyadyastem.web.dto;

public record AuthResponse(String accessToken, UserResponse user) {
}
