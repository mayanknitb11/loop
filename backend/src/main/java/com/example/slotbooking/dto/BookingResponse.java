package com.example.slotbooking.dto;

import com.example.slotbooking.model.BookingStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

public record BookingResponse(
        Long id,
        String bookingRef,
        Long clinicId,
        String clinicName,
        Long slotId,
        LocalDate slotDate,
        LocalTime startTime,
        LocalTime endTime,
        BookingStatus status,
        Instant createdAt,
        Instant cancelledAt,
        Instant holdExpiresAt
) {
}
