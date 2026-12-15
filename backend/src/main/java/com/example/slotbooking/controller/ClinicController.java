package com.example.slotbooking.controller;

import com.example.slotbooking.dto.ApiResponse;
import com.example.slotbooking.dto.ClinicResponse;
import com.example.slotbooking.service.ClinicService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/clinics")
@Tag(name = "Clinics", description = "Clinic listing")
public class ClinicController {

    private final ClinicService clinicService;

    public ClinicController(ClinicService clinicService) {
        this.clinicService = clinicService;
    }

    @GetMapping
    @Operation(summary = "List clinics")
    public ApiResponse<List<ClinicResponse>> getClinics() {
        return ApiResponse.ok(clinicService.getClinics());
    }

    @GetMapping("/{clinicId}")
    @Operation(summary = "Get clinic by id")
    public ApiResponse<ClinicResponse> getClinic(@PathVariable Long clinicId) {
        return ApiResponse.ok(clinicService.getClinic(clinicId));
    }
}
