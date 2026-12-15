package com.example.slotbooking.controller;

import com.example.slotbooking.dto.*;
import com.example.slotbooking.service.BookingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/bookings")
@Tag(name = "Bookings", description = "Book and cancel clinic slots")
public class BookingController {

    private final BookingService bookingService;

    public BookingController(BookingService bookingService) {
        this.bookingService = bookingService;
    }

    @PostMapping("/initiate")
    @Operation(summary = "Initiate booking (locks slot and moves to payment)")
    public ApiResponse<BookingResponse> initiateBooking(@Valid @RequestBody BookingCreateRequest request) {
        return ApiResponse.ok(bookingService.initiateBooking(request));
    }

    @PostMapping("/{bookingId}/payment")
    @Operation(summary = "Confirm mock payment (SUCCESS or FAIL)")
    public ApiResponse<BookingResponse> confirmPayment(@PathVariable Long bookingId,
                                                       @Valid @RequestBody PaymentRequest request) {
        return ApiResponse.ok(bookingService.confirmPayment(bookingId, request));
    }

    @GetMapping("/my")
    @Operation(summary = "Get my bookings (current and past)")
    public ApiResponse<BookingListResponse> myBookings(@RequestParam Long userId) {
        return ApiResponse.ok(bookingService.getMyBookings(userId));
    }

    @PostMapping("/{bookingId}/cancel")
    @Operation(summary = "Cancel a confirmed booking")
    public ApiResponse<BookingResponse> cancelBooking(@PathVariable Long bookingId,
                                                      @Valid @RequestBody BookingCancelRequest request) {
        return ApiResponse.ok(bookingService.cancelBooking(bookingId, request));
    }
}
