package com.example.slotbooking.service;

import com.example.slotbooking.dto.BookingCancelRequest;
import com.example.slotbooking.dto.BookingCreateRequest;
import com.example.slotbooking.dto.BookingListResponse;
import com.example.slotbooking.dto.BookingResponse;
import com.example.slotbooking.dto.PaymentRequest;

public interface BookingService {
    BookingResponse initiateBooking(BookingCreateRequest request);
    BookingResponse confirmPayment(Long bookingId, PaymentRequest request);
    BookingListResponse getMyBookings(Long userId);
    BookingResponse cancelBooking(Long bookingId, BookingCancelRequest request);
}
