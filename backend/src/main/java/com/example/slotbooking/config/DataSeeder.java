package com.example.slotbooking.config;

import com.example.slotbooking.model.Clinic;
import com.example.slotbooking.model.ClinicSlotConfig;
import com.example.slotbooking.repository.ClinicRepository;
import com.example.slotbooking.repository.ClinicSlotConfigRepository;
import com.example.slotbooking.service.SlotService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

@Component
public class DataSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    private final ClinicRepository clinicRepository;
    private final ClinicSlotConfigRepository configRepository;
    private final SlotService slotService;

    public DataSeeder(ClinicRepository clinicRepository,
                      ClinicSlotConfigRepository configRepository,
                      SlotService slotService) {
        this.clinicRepository = clinicRepository;
        this.configRepository = configRepository;
        this.slotService = slotService;
    }

    @Override
    public void run(String... args) {
        if (clinicRepository.count() > 0) {
            log.info("Seed data already present, skipping clinic/config seed");
            // still ensure slots exist for next days
            generateSlotsForAllClinics();
            return;
        }

        Clinic clinic1 = clinicRepository.save(Clinic.builder()
                .name("City Care Clinic")
                .addressLine1("12 MG Road")
                .city("Bangalore")
                .state("Karnataka")
                .phone("080-1111-2222")
                .isActive(true)
                .build());

        Clinic clinic2 = clinicRepository.save(Clinic.builder()
                .name("Sunrise Hospital")
                .addressLine1("45 Park Street")
                .city("Mumbai")
                .state("Maharashtra")
                .phone("022-3333-4444")
                .isActive(true)
                .build());

        seedConfig(clinic1, LocalTime.of(9, 0), LocalTime.of(13, 0), 30);
        seedConfig(clinic2, LocalTime.of(10, 0), LocalTime.of(16, 0), 30);

        log.info("Seeded clinics and slot configs");
        generateSlotsForAllClinics();
    }

    private void seedConfig(Clinic clinic, LocalTime open, LocalTime close, int durationMinutes) {
        // Mon-Sat
        for (int day = 1; day <= 6; day++) {
            configRepository.save(ClinicSlotConfig.builder()
                    .clinic(clinic)
                    .dayOfWeek(day)
                    .openTime(open)
                    .closeTime(close)
                    .slotDurationMinutes(durationMinutes)
                    .isActive(true)
                    .build());
        }
    }

    private void generateSlotsForAllClinics() {
        LocalDate from = LocalDate.now();
        LocalDate to = from.plusDays(7);
        List<Clinic> clinics = clinicRepository.findAll();
        for (Clinic clinic : clinics) {
            try {
                int created = slotService.generateSlots(clinic.getId(), from, to);
                log.info("Generated {} slots for clinicId={} ({} to {})", created, clinic.getId(), from, to);
            } catch (Exception e) {
                log.warn("Could not generate slots for clinicId={}: {}", clinic.getId(), e.getMessage());
            }
        }
    }
}
