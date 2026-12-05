package br.edu.ifsp.kaluana.guardian;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/guardian/consents")
@PreAuthorize("hasRole('RESPONSIBLE')")
public class GuardianController {

    private final MinorConsentService service;

    public GuardianController(MinorConsentService service) {
        this.service = service;
    }

    @PostMapping("/{minorId}")
    @ResponseStatus(HttpStatus.CREATED)
    public void give(@AuthenticationPrincipal UUID guardianId, @PathVariable UUID minorId) {
        service.give(guardianId, minorId);
    }

    @DeleteMapping("/{minorId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revoke(@AuthenticationPrincipal UUID guardianId, @PathVariable UUID minorId) {
        service.revoke(guardianId, minorId);
    }
}
