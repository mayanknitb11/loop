package com.example.slotbooking.repository;

import com.example.slotbooking.model.Slot;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface SlotRepository extends JpaRepository<Slot, Long> {

    List<Slot> findByClinicIdAndSlotDateOrderByStartTimeAsc(Long clinicId, LocalDate slotDate);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM Slot s WHERE s.id = :id")
    Optional<Slot> findByIdForUpdate(@Param("id") Long id);

    boolean existsByClinicIdAndSlotDateAndStartTime(Long clinicId, LocalDate slotDate, java.time.LocalTime startTime);

    List<Slot> findByClinicIdAndSlotDateAndStatus(Long clinicId, LocalDate slotDate, com.example.slotbooking.model.SlotStatus status);
}
