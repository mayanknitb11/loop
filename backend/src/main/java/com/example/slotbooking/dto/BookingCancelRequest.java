package com.example.slotbooking.dto;

import jakarta.validation.constraints.NotNull;

public record BookingCancelRequest(
        @NotNull(message = "userId is required")
        Long userId
) {
}
