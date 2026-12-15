package com.example.slotbooking.repository;

import com.example.slotbooking.model.Booking;
import com.example.slotbooking.model.BookingStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface BookingRepository extends JpaRepository<Booking, Long> {

    boolean existsBySlotIdAndStatus(Long slotId, BookingStatus status);

    Optional<Booking> findFirstBySlotIdAndStatus(Long slotId, BookingStatus status);

    @Query("SELECT b FROM Booking b JOIN FETCH b.slot JOIN FETCH b.clinic WHERE b.user.id = :userId ORDER BY b.createdAt DESC")
    List<Booking> findByUserIdWithDetails(@Param("userId") Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM Booking b JOIN FETCH b.slot WHERE b.id = :id")
    Optional<Booking> findByIdForUpdate(@Param("id") Long id);

    @Query("SELECT b.slot.id FROM Booking b WHERE b.id = :id")
    Optional<Long> findSlotIdByBookingId(@Param("id") Long id);
}
