package com.example.slotbooking.dto;

import jakarta.validation.constraints.NotNull;

public record BookingCreateRequest(
        @NotNull(message = "userId is required")
        Long userId,
        @NotNull(message = "clinicId is required")
        Long clinicId,
        @NotNull(message = "slotId is required")
        Long slotId
) {
}
