package com.example.slotbooking.dto;

import java.util.List;

public record BookingListResponse(
        List<BookingResponse> current,
        List<BookingResponse> past
) {
}
