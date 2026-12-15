package com.example.slotbooking.service.impl;

import com.example.slotbooking.dto.BookingCancelRequest;
import com.example.slotbooking.dto.BookingCreateRequest;
import com.example.slotbooking.dto.BookingListResponse;
import com.example.slotbooking.dto.BookingResponse;
import com.example.slotbooking.dto.PaymentRequest;
import com.example.slotbooking.exception.BusinessException;
import com.example.slotbooking.model.*;
import com.example.slotbooking.repository.BookingRepository;
import com.example.slotbooking.repository.ClinicRepository;
import com.example.slotbooking.repository.SlotRepository;
import com.example.slotbooking.repository.UserRepository;
import com.example.slotbooking.service.BookingService;
import com.example.slotbooking.service.SlotLockService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Service
public class BookingServiceImpl implements BookingService {

    private static final Logger log = LoggerFactory.getLogger(BookingServiceImpl.class);

    private final BookingRepository bookingRepository;
    private final SlotRepository slotRepository;
    private final UserRepository userRepository;
    private final ClinicRepository clinicRepository;
    private final SlotLockService slotLockService;
    private final TransactionTemplate transactionTemplate;
    private final long holdTtlSeconds;

    public BookingServiceImpl(BookingRepository bookingRepository,
                              SlotRepository slotRepository,
                              UserRepository userRepository,
                              ClinicRepository clinicRepository,
                              SlotLockService slotLockService,
                              TransactionTemplate transactionTemplate,
                              @Value("${app.booking.hold-ttl-seconds:120}") long holdTtlSeconds) {
        this.bookingRepository = bookingRepository;
        this.slotRepository = slotRepository;
        this.userRepository = userRepository;
        this.clinicRepository = clinicRepository;
        this.slotLockService = slotLockService;
        this.transactionTemplate = transactionTemplate;
        this.holdTtlSeconds = holdTtlSeconds;
    }

    @Override
    public BookingResponse initiateBooking(BookingCreateRequest request) {
        log.info("Initiate booking userId={} clinicId={} slotId={}", request.userId(), request.clinicId(), request.slotId());

        User user = userRepository.findById(request.userId())
                .orElseThrow(() -> BusinessException.notFound("User not found: " + request.userId()));
        clinicRepository.findById(request.clinicId())
                .orElseThrow(() -> BusinessException.notFound("Clinic not found: " + request.clinicId()));

        // If a stale hold exists (redis TTL expired), clean it up so slot can be reused.
        cleanupExpiredHoldIfNeeded(request.slotId());

        String token = slotLockService.acquireLock(request.slotId());
        if (token == null) {
            log.warn("Slot lock contention slotId={}", request.slotId());
            throw BusinessException.conflict("Slot is currently held by another user. Please try again later.");
        }

        try {
            BookingResponse response = transactionTemplate.execute(status -> {
                Booking booking = initiateBookingInTx(request, user, token);
                return toResponse(booking);
            });
            log.info("Booking initiated bookingRef={} slotId={} holdTtlSeconds={}", response.bookingRef(), request.slotId(), holdTtlSeconds);
            return response;
        } catch (RuntimeException ex) {
            // If DB fails after lock acquired, release lock to avoid orphan lock.
            slotLockService.releaseLock(request.slotId(), token);
            throw ex;
        }
    }

    private Booking initiateBookingInTx(BookingCreateRequest request, User user, String token) {
        Slot slot = slotRepository.findByIdForUpdate(request.slotId())
                .orElseThrow(() -> BusinessException.notFound("Slot not found: " + request.slotId()));

        if (!slot.getClinic().getId().equals(request.clinicId())) {
            throw BusinessException.badRequest("Slot does not belong to the selected clinic");
        }
        if (isPastSlot(slot)) {
            throw BusinessException.badRequest("Cannot book a past slot");
        }
        if (slot.getStatus() == SlotStatus.BOOKED) {
            throw BusinessException.conflict("Slot is already booked");
        }
        if (slot.getStatus() == SlotStatus.HELD) {
            // Should have been cleaned up if expired; if still held, block.
            throw BusinessException.conflict("Slot is currently on hold for payment. Please try again later.");
        }
        if (bookingRepository.existsBySlotIdAndStatus(slot.getId(), BookingStatus.CONFIRMED)) {
            throw BusinessException.conflict("Slot is already booked");
        }

        slot.setStatus(SlotStatus.HELD);
        slotRepository.save(slot);

        Booking booking = Booking.builder()
                .bookingRef(generateBookingRef())
                .clinic(slot.getClinic())
                .slot(slot)
                .user(user)
                .status(BookingStatus.PENDING_PAYMENT)
                .holdToken(token)
                .holdExpiresAt(Instant.now().plusSeconds(holdTtlSeconds))
                .build();
        return bookingRepository.save(booking);
    }

    @Override
    public BookingResponse confirmPayment(Long bookingId, PaymentRequest request) {
        log.info("Payment confirmation bookingId={} userId={} paymentStatus={}", bookingId, request.userId(), request.paymentStatus());
        String normalizedStatus = request.paymentStatus().trim().toUpperCase();
        if (!normalizedStatus.equals("SUCCESS") && !normalizedStatus.equals("FAIL")) {
            throw BusinessException.badRequest("paymentStatus must be SUCCESS or FAIL");
        }

        // Load slot id for lock checks/cleanup
        Long slotId = bookingRepository.findSlotIdByBookingId(bookingId)
                .orElseThrow(() -> BusinessException.notFound("Booking not found: " + bookingId));

        // If redis lock is gone, the hold expired.
        if (!slotLockService.isLocked(slotId)) {
            // Cleanup DB state if needed
            cleanupExpiredHoldIfNeeded(slotId);
            throw BusinessException.badRequest("Booking hold expired. Please select the slot again.");
        }

        try {
            BookingResponse response = transactionTemplate.execute(status -> confirmPaymentInTx(bookingId, request.userId(), normalizedStatus));
            return response;
        } finally {
            // Release lock after payment attempt (success or fail). For SUCCESS slot is BOOKED; for FAIL slot is OPEN.
            // We don't know token here; best-effort cleanup by deleting key is not safe without token.
            // So we release by reading booking token in tx result path is complex. Instead, we release using token from DB.
            releaseLockForBooking(bookingId, slotId);
        }
    }

    private BookingResponse confirmPaymentInTx(Long bookingId, Long userId, String paymentStatus) {
        Booking booking = bookingRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() -> BusinessException.notFound("Booking not found: " + bookingId));

        if (!booking.getUser().getId().equals(userId)) {
            throw BusinessException.badRequest("You can only confirm payment for your own booking");
        }
        if (booking.getStatus() == BookingStatus.CONFIRMED) {
            throw BusinessException.badRequest("Booking is already confirmed");
        }
        if (booking.getStatus() == BookingStatus.FAILED || booking.getStatus() == BookingStatus.CANCELLED) {
            throw BusinessException.badRequest("Booking is no longer active");
        }
        if (booking.getStatus() != BookingStatus.PENDING_PAYMENT) {
            throw BusinessException.badRequest("Booking is not pending payment");
        }
        if (booking.getHoldExpiresAt() != null && booking.getHoldExpiresAt().isBefore(Instant.now())) {
            // Mark as failed/expired and release slot
            Slot expiredSlot = slotRepository.findByIdForUpdate(booking.getSlot().getId())
                    .orElseThrow(() -> BusinessException.notFound("Slot not found for booking"));
            booking.setStatus(BookingStatus.FAILED);
            if (expiredSlot.getStatus() == SlotStatus.HELD) {
                expiredSlot.setStatus(SlotStatus.OPEN);
                slotRepository.save(expiredSlot);
            }
            bookingRepository.save(booking);
            throw BusinessException.badRequest("Booking hold expired. Please select the slot again.");
        }

        Slot slot = slotRepository.findByIdForUpdate(booking.getSlot().getId())
                .orElseThrow(() -> BusinessException.notFound("Slot not found for booking"));

        if ("SUCCESS".equals(paymentStatus)) {
            booking.setStatus(BookingStatus.CONFIRMED);
            booking.setHoldToken(null);
            booking.setHoldExpiresAt(null);
            slot.setStatus(SlotStatus.BOOKED);
            slotRepository.save(slot);
            bookingRepository.save(booking);
            log.info("Payment success: booking confirmed bookingId={} slotId={}", booking.getId(), slot.getId());
        } else {
            booking.setStatus(BookingStatus.FAILED);
            booking.setHoldToken(null);
            booking.setHoldExpiresAt(null);
            slot.setStatus(SlotStatus.OPEN);
            slotRepository.save(slot);
            bookingRepository.save(booking);
            log.info("Payment failed: booking marked FAILED bookingId={} slotId={}", booking.getId(), slot.getId());
        }

        return toResponse(booking);
    }

    private void releaseLockForBooking(Long bookingId, Long slotId) {
        try {
            bookingRepository.findById(bookingId).ifPresent(b -> slotLockService.releaseLock(slotId, b.getHoldToken()));
        } catch (Exception e) {
            log.warn("Could not release lock for bookingId={} slotId={}", bookingId, slotId, e);
        }
    }

    @Override
    public BookingListResponse getMyBookings(Long userId) {
        userRepository.findById(userId)
                .orElseThrow(() -> BusinessException.notFound("User not found: " + userId));

        List<Booking> bookings = bookingRepository.findByUserIdWithDetails(userId);
        LocalDate today = LocalDate.now();
        LocalTime now = LocalTime.now();

        List<BookingResponse> current = bookings.stream()
                .filter(b -> isCurrent(b, today, now))
                .sorted(Comparator.comparing((Booking b) -> b.getSlot().getSlotDate())
                        .thenComparing(b -> b.getSlot().getStartTime()))
                .map(this::toResponse)
                .toList();

        List<BookingResponse> past = bookings.stream()
                .filter(b -> !isCurrent(b, today, now))
                .sorted(Comparator.comparing((Booking b) -> b.getSlot().getSlotDate())
                        .thenComparing((Booking b) -> b.getSlot().getStartTime()).reversed())
                .map(this::toResponse)
                .toList();

        return new BookingListResponse(current, past);
    }

    @Override
    public BookingResponse cancelBooking(Long bookingId, BookingCancelRequest request) {
        Long slotIdForLock = bookingRepository.findSlotIdByBookingId(bookingId)
                .orElseThrow(() -> BusinessException.notFound("Booking not found: " + bookingId));
        String token = slotLockService.acquireLock(slotIdForLock);
        if (token == null) {
            throw BusinessException.conflict("Slot is busy. Please retry.");
        }
        try {
            BookingResponse response = transactionTemplate.execute(status -> {
                Booking cancelled = cancelBookingInTx(bookingId, request.userId());
                return toResponse(cancelled);
            });
            log.info("Booking cancelled bookingId={} slotId={}", bookingId, slotIdForLock);
            return response;
        } finally {
            slotLockService.releaseLock(slotIdForLock, token);
        }
    }

    private Booking cancelBookingInTx(Long bookingId, Long userId) {
        Booking booking = bookingRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() -> BusinessException.notFound("Booking not found: " + bookingId));

        if (!booking.getUser().getId().equals(userId)) {
            throw BusinessException.badRequest("You can only cancel your own booking");
        }
        if (booking.getStatus() == BookingStatus.CANCELLED) {
            throw BusinessException.badRequest("Booking is already cancelled");
        }
        if (booking.getStatus() != BookingStatus.CONFIRMED) {
            throw BusinessException.badRequest("Only confirmed bookings can be cancelled");
        }

        booking.setStatus(BookingStatus.CANCELLED);
        booking.setCancelledAt(Instant.now());
        bookingRepository.save(booking);

        Slot slot = slotRepository.findByIdForUpdate(booking.getSlot().getId())
                .orElseThrow(() -> BusinessException.notFound("Slot not found for booking"));
        slot.setStatus(SlotStatus.OPEN);
        slotRepository.save(slot);

        return booking;
    }

    private void cleanupExpiredHoldIfNeeded(Long slotId) {
        try {
            transactionTemplate.execute(status -> {
                Slot slot = slotRepository.findByIdForUpdate(slotId).orElse(null);
                if (slot == null || slot.getStatus() != SlotStatus.HELD) {
                    return null;
                }
                boolean redisLocked = slotLockService.isLocked(slotId);
                if (redisLocked) {
                    return null; // still actively held
                }
                // Redis TTL expired but DB still HELD -> release.
                bookingRepository.findFirstBySlotIdAndStatus(slotId, BookingStatus.PENDING_PAYMENT).ifPresent(b -> {
                    b.setStatus(BookingStatus.FAILED);
                    b.setHoldToken(null);
                    b.setHoldExpiresAt(null);
                    bookingRepository.save(b);
                });
                slot.setStatus(SlotStatus.OPEN);
                slotRepository.save(slot);
                log.info("Cleaned up expired hold for slotId={}", slotId);
                return null;
            });
        } catch (Exception e) {
            log.warn("Failed to cleanup expired hold for slotId={}", slotId, e);
        }
    }

    private boolean isPastSlot(Slot slot) {
        LocalDate today = LocalDate.now();
        LocalTime now = LocalTime.now();
        if (slot.getSlotDate().isBefore(today)) return true;
        return slot.getSlotDate().isEqual(today) && !slot.getStartTime().isAfter(now);
    }

    private boolean isCurrent(Booking booking, LocalDate today, LocalTime now) {
        if (booking.getStatus() == BookingStatus.CANCELLED || booking.getStatus() == BookingStatus.FAILED) {
            // pending payment is current so user can complete it
            return false;
        }
        if (booking.getStatus() == BookingStatus.PENDING_PAYMENT) {
            return true;
        }
        Slot slot = booking.getSlot();
        if (slot.getSlotDate().isAfter(today)) return true;
        return slot.getSlotDate().isEqual(today) && slot.getEndTime().isAfter(now);
    }

    private String generateBookingRef() {
        return "BK" + UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase();
    }

    private BookingResponse toResponse(Booking booking) {
        Slot slot = booking.getSlot();
        return new BookingResponse(
                booking.getId(),
                booking.getBookingRef(),
                booking.getClinic().getId(),
                booking.getClinic().getName(),
                slot.getId(),
                slot.getSlotDate(),
                slot.getStartTime(),
                slot.getEndTime(),
                booking.getStatus(),
                booking.getCreatedAt(),
                booking.getCancelledAt(),
                booking.getHoldExpiresAt()
        );
    }
}
