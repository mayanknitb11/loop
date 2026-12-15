package com.example.slotbooking.dto;

public record ClinicResponse(
        Long id,
        String name,
        String addressLine1,
        String city,
        String state,
        String phone
) {
}
