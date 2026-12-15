package com.example.slotbooking.controller;

import com.example.slotbooking.dto.ApiResponse;
import com.example.slotbooking.dto.SlotResponse;
import com.example.slotbooking.service.SlotService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/clinics/{clinicId}/slots")
@Tag(name = "Slots", description = "Clinic slots")
public class SlotController {

    private final SlotService slotService;

    public SlotController(SlotService slotService) {
        this.slotService = slotService;
    }

    @GetMapping
    @Operation(summary = "Get slots for a clinic by date")
    public ApiResponse<List<SlotResponse>> getSlots(
            @PathVariable Long clinicId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ApiResponse.ok(slotService.getSlots(clinicId, date));
    }
}
