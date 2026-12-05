package br.edu.ifsp.kaluana.responsible;

import java.util.List;
import java.util.UUID;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/responsible")
@PreAuthorize("hasRole('RESPONSIBLE')")
public class ResponsibleController {

    private final DependentsService service;

    public ResponsibleController(DependentsService service) {
        this.service = service;
    }

    @GetMapping("/dependents")
    public List<DependentsService.Dependent> dependents(@AuthenticationPrincipal UUID responsibleId) {
        return service.list(responsibleId);
    }
}
