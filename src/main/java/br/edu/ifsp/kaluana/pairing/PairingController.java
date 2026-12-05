package br.edu.ifsp.kaluana.pairing;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import br.edu.ifsp.kaluana.user.UserRole;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/pairing")
public class PairingController {

    private final PairingService pairingService;

    public PairingController(PairingService pairingService) {
        this.pairingService = pairingService;
    }

    @PostMapping("/validate-code")
    public ResponseEntity<ValidateCodeResponseDTO> validateCode(@Valid @RequestBody ValidateCodeRequestDTO request) {
        return ResponseEntity.ok(pairingService.validateCode(request.code()));
    }

    @PostMapping("/generate-code")
    @PreAuthorize("hasRole('PRIMARY')")
    public ResponseEntity<GenerateCodeResponseDTO> generateCode(Authentication authentication) {
        UUID primaryUserId = (UUID) authentication.getPrincipal();
        return ResponseEntity.ok(pairingService.generateCode(primaryUserId));
    }

    @PostMapping("/link-by-code")
    @PreAuthorize("hasAnyRole('RESPONSIBLE', 'PROFESSIONAL')")
    public ResponseEntity<LinkedUserResponseDTO> linkByCode(
            Authentication authentication,
            @Valid @RequestBody ValidateCodeRequestDTO request) {
        UUID viewerId = (UUID) authentication.getPrincipal();
        UserRole role = UserRole.valueOf(authentication.getAuthorities().iterator().next().getAuthority().substring("ROLE_".length()));
        return ResponseEntity.status(org.springframework.http.HttpStatus.CREATED).body(pairingService.linkByCode(viewerId, role, request.code()));
    }

    @GetMapping("/links")
    public List<LinkedUserResponseDTO> listLinks(@AuthenticationPrincipal UUID userId) {
        return pairingService.listLinks(userId);
    }

    @PutMapping("/links/{responsibleId}/permissions")
    @PreAuthorize("hasRole('PRIMARY')")
    public LinkPermissionsDTO updatePermissions(
            @AuthenticationPrincipal UUID userId,
            @PathVariable UUID responsibleId,
            @Valid @RequestBody LinkPermissionsDTO request) {
        return pairingService.updatePermissions(userId, responsibleId, request);
    }

    @DeleteMapping("/links/{otherUserId}")
    public ResponseEntity<Void> unlink(@AuthenticationPrincipal UUID userId, @PathVariable UUID otherUserId) {
        pairingService.unlink(userId, otherUserId);
        return ResponseEntity.noContent().build();
    }

}
