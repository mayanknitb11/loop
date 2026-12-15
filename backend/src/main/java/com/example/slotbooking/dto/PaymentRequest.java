package com.example.slotbooking.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record PaymentRequest(
        @NotNull(message = "userId is required")
        Long userId,

        @NotBlank(message = "paymentStatus is required (SUCCESS or FAIL)")
        String paymentStatus
) {
}
