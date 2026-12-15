package com.example.slotbooking.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UserLoginRequest(
        @NotBlank(message = "userName is required")
        @Size(max = 50, message = "userName must be <= 50 chars")
        String userName
) {
}
