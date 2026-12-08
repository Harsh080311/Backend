package com.roxilear.ecommerce.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class AuthDtos {

    public record RegisterRequest(
            @NotBlank(message = "Full name is required")
            @Size(min = 2, max = 100, message = "Full name must be between 2 and 100 characters")
            String fullName,

            @NotBlank(message = "Email is required")
            @Email(message = "Please enter a valid email address")
            String email,

            @NotBlank(message = "Password is required")
            @Size(min = 6, max = 64, message = "Password must be at least 6 characters")
            String password,

            @Size(max = 30, message = "Phone must be at most 30 characters")
            String phone,

            @Size(max = 400, message = "Address must be at most 400 characters")
            String address,

            @Size(max = 100)
            String city,

            @Size(max = 20)
            String postalCode
    ) {}

    public record LoginRequest(
            @NotBlank(message = "Email is required")
            @Email(message = "Please enter a valid email address")
            String email,

            @NotBlank(message = "Password is required")
            String password
    ) {}

    public record UpdateProfileRequest(
            @NotBlank(message = "Full name is required")
            @Size(min = 2, max = 100)
            String fullName,

            @Size(max = 30)
            String phone,

            @Size(max = 400)
            String address,

            @Size(max = 100)
            String city,

            @Size(max = 20)
            String postalCode
    ) {}

    public record ChangePasswordRequest(
            @NotBlank(message = "Current password is required")
            String currentPassword,

            @NotBlank(message = "New password is required")
            @Size(min = 6, max = 64, message = "New password must be at least 6 characters")
            String newPassword
    ) {}

    public record UserProfileResponse(
            Long id,
            String fullName,
            String email,
            String phone,
            String address,
            String city,
            String postalCode,
            String role,
            boolean active
    ) {}

    public record AuthResponse(
            String token,
            UserProfileResponse user
    ) {}
}
