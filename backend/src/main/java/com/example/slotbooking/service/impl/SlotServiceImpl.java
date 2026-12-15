package com.example.slotbooking.service.impl;

import com.example.slotbooking.dto.SlotResponse;
import com.example.slotbooking.exception.BusinessException;
import com.example.slotbooking.model.*;
import com.example.slotbooking.repository.BookingRepository;
import com.example.slotbooking.repository.ClinicRepository;
import com.example.slotbooking.repository.ClinicSlotConfigRepository;
import com.example.slotbooking.repository.SlotRepository;
import com.example.slotbooking.service.SlotLockService;
import com.example.slotbooking.service.SlotService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

@Service
public class SlotServiceImpl implements SlotService {

    private static final Logger log = LoggerFactory.getLogger(SlotServiceImpl.class);

    private final ClinicRepository clinicRepository;
    private final ClinicSlotConfigRepository configRepository;
    private final SlotRepository slotRepository;
    private final BookingRepository bookingRepository;
    private final SlotLockService slotLockService;
    private final TransactionTemplate transactionTemplate;

    public SlotServiceImpl(ClinicRepository clinicRepository,
                           ClinicSlotConfigRepository configRepository,
                           SlotRepository slotRepository,
                           BookingRepository bookingRepository,
                           SlotLockService slotLockService,
                           TransactionTemplate transactionTemplate) {
        this.clinicRepository = clinicRepository;
        this.configRepository = configRepository;
        this.slotRepository = slotRepository;
        this.bookingRepository = bookingRepository;
        this.slotLockService = slotLockService;
        this.transactionTemplate = transactionTemplate;
    }

    @Override
    public List<SlotResponse> getSlots(Long clinicId, LocalDate date) {
        if (!clinicRepository.existsById(clinicId)) {
            throw BusinessException.notFound("Clinic not found: " + clinicId);
        }
        cleanupExpiredHolds(clinicId, date);
        return slotRepository.findByClinicIdAndSlotDateOrderByStartTimeAsc(clinicId, date)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    private void cleanupExpiredHolds(Long clinicId, LocalDate date) {
        List<Slot> heldSlots = slotRepository.findByClinicIdAndSlotDateAndStatus(clinicId, date, SlotStatus.HELD);
        for (Slot held : heldSlots) {
            boolean locked = slotLockService.isLocked(held.getId());
            if (!locked) {
                try {
                    transactionTemplate.execute(status -> {
                        Slot slot = slotRepository.findByIdForUpdate(held.getId()).orElse(null);
                        if (slot == null || slot.getStatus() != SlotStatus.HELD) return null;
                        if (slotLockService.isLocked(slot.getId())) return null;
                        bookingRepository.findFirstBySlotIdAndStatus(slot.getId(), BookingStatus.PENDING_PAYMENT)
                                .ifPresent(b -> {
                                    b.setStatus(BookingStatus.FAILED);
                                    b.setHoldToken(null);
                                    b.setHoldExpiresAt(null);
                                    bookingRepository.save(b);
                                });
                        slot.setStatus(SlotStatus.OPEN);
                        slotRepository.save(slot);
                        log.info("Released expired held slotId={}", slot.getId());
                        return null;
                    });
                } catch (Exception e) {
                    log.warn("Failed to cleanup held slotId={}", held.getId(), e);
                }
            }
        }
    }

    @Override
    @Transactional
    public int generateSlots(Long clinicId, LocalDate from, LocalDate to) {
        Clinic clinic = clinicRepository.findById(clinicId)
                .orElseThrow(() -> BusinessException.notFound("Clinic not found: " + clinicId));
        if (from == null || to == null || to.isBefore(from)) {
            throw BusinessException.badRequest("Invalid date range");
        }
        List<ClinicSlotConfig> configs = configRepository.findByClinicIdAndIsActiveTrue(clinicId);
        if (configs.isEmpty()) {
            throw BusinessException.badRequest("No active slot config found for clinic: " + clinicId);
        }

        int created = 0;
        for (LocalDate date = from; !date.isAfter(to); date = date.plusDays(1)) {
            int dayOfWeek = date.getDayOfWeek().getValue(); // 1=Mon..7=Sun
            for (ClinicSlotConfig config : configs) {
                if (!config.getDayOfWeek().equals(dayOfWeek)) {
                    continue;
                }
                LocalTime cursor = config.getOpenTime();
                while (cursor.plusMinutes(config.getSlotDurationMinutes()).compareTo(config.getCloseTime()) <= 0) {
                    LocalTime end = cursor.plusMinutes(config.getSlotDurationMinutes());
                    boolean exists = slotRepository.existsByClinicIdAndSlotDateAndStartTime(clinicId, date, cursor);
                    if (!exists) {
                        Slot slot = Slot.builder()
                                .clinic(clinic)
                                .slotDate(date)
                                .startTime(cursor)
                                .endTime(end)
                                .status(SlotStatus.OPEN)
                                .build();
                        slotRepository.save(slot);
                        created++;
                    }
                    cursor = end;
                }
            }
        }
        return created;
    }

    private SlotResponse toResponse(Slot slot) {
        return new SlotResponse(
                slot.getId(),
                slot.getClinic().getId(),
                slot.getSlotDate(),
                slot.getStartTime(),
                slot.getEndTime(),
                slot.getStatus()
        );
    }
}
