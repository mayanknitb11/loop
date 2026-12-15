package com.example.slotbooking.repository;

import com.example.slotbooking.model.ClinicSlotConfig;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ClinicSlotConfigRepository extends JpaRepository<ClinicSlotConfig, Long> {
    List<ClinicSlotConfig> findByClinicIdAndIsActiveTrue(Long clinicId);
}
