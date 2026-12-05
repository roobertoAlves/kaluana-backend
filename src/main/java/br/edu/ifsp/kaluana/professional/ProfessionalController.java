package br.edu.ifsp.kaluana.professional;

import java.time.LocalDate;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import br.edu.ifsp.kaluana.professional.PatientDTOs.PatientPage;
import br.edu.ifsp.kaluana.professional.PatientDTOs.PatientSummary;

@RestController
@RequestMapping("/api/professional")
@PreAuthorize("hasRole('PROFESSIONAL')")
public class ProfessionalController {

    private final ProfessionalService service;

    public ProfessionalController(ProfessionalService service) {
        this.service = service;
    }

    @GetMapping("/patients")
    public PatientPage patients(
            @AuthenticationPrincipal UUID professionalId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return service.patients(professionalId, page, size);
    }

    @GetMapping("/patients/{patientId}/summary")
    public PatientSummary summary(
            @AuthenticationPrincipal UUID professionalId,
            @PathVariable UUID patientId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return service.summary(professionalId, patientId, from, to);
    }
}
