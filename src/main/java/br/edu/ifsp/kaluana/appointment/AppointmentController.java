package br.edu.ifsp.kaluana.appointment;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import br.edu.ifsp.kaluana.appointment.AppointmentDTOs.AgreementsRequest;
import br.edu.ifsp.kaluana.appointment.AppointmentDTOs.AppointmentRequest;
import br.edu.ifsp.kaluana.appointment.AppointmentDTOs.AppointmentResponse;
import br.edu.ifsp.kaluana.appointment.AppointmentDTOs.ItemRequest;
import br.edu.ifsp.kaluana.appointment.AppointmentDTOs.ItemResponse;
import br.edu.ifsp.kaluana.task.TaskResponseDTO;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/appointments")
public class AppointmentController {

    private final AppointmentService service;

    public AppointmentController(AppointmentService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasRole('PRIMARY')")
    public List<AppointmentResponse> list(@AuthenticationPrincipal UUID userId) {
        return service.upcoming(userId);
    }

    @PostMapping
    @PreAuthorize("hasRole('PRIMARY')")
    @ResponseStatus(HttpStatus.CREATED)
    public AppointmentResponse create(@AuthenticationPrincipal UUID userId, @Valid @RequestBody AppointmentRequest request) {
        return service.create(userId, request);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('PRIMARY')")
    public AppointmentResponse get(@AuthenticationPrincipal UUID userId, @PathVariable UUID id) {
        return service.get(userId, id);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('PRIMARY')")
    public AppointmentResponse update(@AuthenticationPrincipal UUID userId, @PathVariable UUID id,
            @Valid @RequestBody AppointmentRequest request) {
        return service.update(userId, id, request);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('PRIMARY')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal UUID userId, @PathVariable UUID id) {
        service.delete(userId, id);
    }

    @GetMapping("/{id}/items")
    @PreAuthorize("hasRole('PRIMARY')")
    public List<ItemResponse> items(@AuthenticationPrincipal UUID userId, @PathVariable UUID id) {
        return service.get(userId, id).items();
    }

    @PostMapping("/{id}/items")
    @PreAuthorize("hasRole('PRIMARY')")
    @ResponseStatus(HttpStatus.CREATED)
    public ItemResponse addItem(@AuthenticationPrincipal UUID userId, @PathVariable UUID id, @Valid @RequestBody ItemRequest request) {
        return service.addItem(userId, id, request);
    }

    @PutMapping("/{id}/items/{itemId}")
    @PreAuthorize("hasRole('PRIMARY')")
    public ItemResponse updateItem(@AuthenticationPrincipal UUID userId, @PathVariable UUID id, @PathVariable UUID itemId,
            @Valid @RequestBody ItemRequest request) {
        return service.updateItem(userId, id, itemId, request);
    }

    @DeleteMapping("/{id}/items/{itemId}")
    @PreAuthorize("hasRole('PRIMARY')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteItem(@AuthenticationPrincipal UUID userId, @PathVariable UUID id, @PathVariable UUID itemId) {
        service.deleteItem(userId, id, itemId);
    }

    @PutMapping("/{id}/agenda")
    @PreAuthorize("hasRole('PRIMARY')")
    public AppointmentResponse shareAgenda(@AuthenticationPrincipal UUID userId, @PathVariable UUID id,
            @Valid @RequestBody AppointmentDTOs.AgendaRequest request) {
        return service.shareAgenda(userId, id, request.text());
    }

    @PostMapping("/{id}/agreements")
    @PreAuthorize("hasRole('PRIMARY')")
    @ResponseStatus(HttpStatus.CREATED)
    public List<TaskResponseDTO> agreements(@AuthenticationPrincipal UUID userId, @PathVariable UUID id,
            @Valid @RequestBody AgreementsRequest request) {
        return service.createAgreements(userId, id, request);
    }

    @GetMapping("/linked/{primaryUserId}")
    @PreAuthorize("hasAnyRole('RESPONSIBLE', 'PROFESSIONAL')")
    public List<AppointmentResponse> linked(@AuthenticationPrincipal UUID viewerId, @PathVariable UUID primaryUserId) {
        return service.linked(viewerId, primaryUserId);
    }
}
