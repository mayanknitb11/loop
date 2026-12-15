package com.example.slotbooking.service.impl;

import com.example.slotbooking.dto.ClinicResponse;
import com.example.slotbooking.exception.BusinessException;
import com.example.slotbooking.model.Clinic;
import com.example.slotbooking.repository.ClinicRepository;
import com.example.slotbooking.service.ClinicService;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class ClinicServiceImpl implements ClinicService {

    private final ClinicRepository clinicRepository;

    public ClinicServiceImpl(ClinicRepository clinicRepository) {
        this.clinicRepository = clinicRepository;
    }

    @Override
    public List<ClinicResponse> getClinics() {
        return clinicRepository.findByIsActiveTrueOrderByNameAsc()
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Override
    public ClinicResponse getClinic(Long clinicId) {
        Clinic clinic = clinicRepository.findById(clinicId)
                .orElseThrow(() -> BusinessException.notFound("Clinic not found: " + clinicId));
        return toResponse(clinic);
    }

    private ClinicResponse toResponse(Clinic clinic) {
        return new ClinicResponse(
                clinic.getId(),
                clinic.getName(),
                clinic.getAddressLine1(),
                clinic.getCity(),
                clinic.getState(),
                clinic.getPhone()
        );
    }
}
