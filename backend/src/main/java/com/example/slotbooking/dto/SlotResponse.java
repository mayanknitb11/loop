package com.example.slotbooking.dto;

import com.example.slotbooking.model.SlotStatus;

import java.time.LocalDate;
import java.time.LocalTime;

public record SlotResponse(
        Long id,
        Long clinicId,
        LocalDate slotDate,
        LocalTime startTime,
        LocalTime endTime,
        SlotStatus status
) {
}
