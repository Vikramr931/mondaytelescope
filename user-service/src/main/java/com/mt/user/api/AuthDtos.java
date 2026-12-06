package com.mt.user.api;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public final class AuthDtos {
    private AuthDtos() {}

    public record RegisterRequest(
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(min = 8, max = 72) String password) {}   // BCrypt only reads the first 72 bytes

    public record LoginRequest(@NotBlank String email, @NotBlank String password) {}

    public record UserResponse(UUID id, String email, String role) {}

    public record TokenResponse(String accessToken, String tokenType, long expiresInSeconds) {}
}