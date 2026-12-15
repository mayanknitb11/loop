package com.example.slotbooking.service;

import com.example.slotbooking.dto.SlotResponse;

import java.time.LocalDate;
import java.util.List;

public interface SlotService {
    List<SlotResponse> getSlots(Long clinicId, LocalDate date);
    int generateSlots(Long clinicId, LocalDate from, LocalDate to);
}
