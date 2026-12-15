package com.example.slotbooking.repository;

import com.example.slotbooking.model.Clinic;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ClinicRepository extends JpaRepository<Clinic, Long> {
    List<Clinic> findByIsActiveTrueOrderByNameAsc();
}
