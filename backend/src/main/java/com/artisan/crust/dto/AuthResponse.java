package com.artisan.crust.dto;

public record AuthResponse(String token, long expiresInSeconds, UserResponse user) {
}
