package com.example.slotbooking.service;

import com.example.slotbooking.dto.ClinicResponse;

import java.util.List;

public interface ClinicService {
    List<ClinicResponse> getClinics();
    ClinicResponse getClinic(Long clinicId);
}
