package br.edu.ifsp.kaluana.guardian;

import java.time.Clock;
import java.time.LocalDate;
import java.time.Period;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import br.edu.ifsp.kaluana.pairing.LinkRelationship;
import br.edu.ifsp.kaluana.pairing.ResponsibleLink;
import br.edu.ifsp.kaluana.pairing.ResponsibleLinkRepository;
import br.edu.ifsp.kaluana.user.User;
import br.edu.ifsp.kaluana.user.UserRepository;
import br.edu.ifsp.kaluana.user.UserRole;

/**
 * Regra para menores (ECA: criança até 11 anos; LGPD art. 14 §1): abaixo de 12 anos a conta só compartilha dados
 * depois do consentimento de um responsável legal vinculado como FAMILY. De 12 a 17 anos a conta é própria.
 * Regra a confirmar com o orientador.
 */
@Service
public class MinorConsentService {

    public static final int CHILD_AGE_LIMIT = 12;
    public static final String BLOCKED_MESSAGE =
            "Esta conta é de menor de 12 anos. Um responsável legal precisa dar o consentimento antes de compartilhar dados.";

    private final GuardianConsentRepository consents;
    private final ResponsibleLinkRepository links;
    private final UserRepository users;
    private final Clock clock;

    public MinorConsentService(GuardianConsentRepository consents, ResponsibleLinkRepository links, UserRepository users, Clock clock) {
        this.consents = consents;
        this.links = links;
        this.users = users;
        this.clock = clock;
    }

    public static boolean isChild(LocalDate birthDate, LocalDate today) {
        return birthDate != null && Period.between(birthDate, today).getYears() < CHILD_AGE_LIMIT;
    }

    /** Sem data de nascimento a conta é tratada como de adulto (o app pede a data no perfil). */
    @Transactional(readOnly = true)
    public boolean sharingAllowed(UUID primaryUserId) {
        return users.findById(primaryUserId)
                .map(user -> sharingAllowed(user))
                .orElse(false);
    }

    @Transactional(readOnly = true)
    public boolean sharingAllowed(User primary) {
        return !isChild(primary.getBirthDate(), LocalDate.now(clock)) || consents.hasValidConsent(primary.getId());
    }

    @Transactional
    public void give(UUID guardianId, UUID minorId) {
        User guardian = users.findById(guardianId).orElseThrow(() -> notFound("Usuário não encontrado."));
        User minor = users.findById(minorId).orElseThrow(() -> notFound("Menor não encontrado."));
        if (guardian.getRole() != UserRole.RESPONSIBLE) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Só um responsável pode dar este consentimento.");
        }
        ResponsibleLink link = links.findByResponsibleIdAndPrimaryUserId(guardianId, minorId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Você não tem vínculo com esta conta."));
        if (link.getRelationship() != LinkRelationship.FAMILY) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "O consentimento é dado por um familiar responsável legal.");
        }
        if (!isChild(minor.getBirthDate(), LocalDate.now(clock))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Esta conta não precisa de consentimento.");
        }
        if (consents.findByMinorIdAndGuardianIdAndRevokedAtIsNull(minorId, guardianId).isEmpty()) {
            consents.save(new GuardianConsent(minorId, guardianId));
        }
    }

    @Transactional
    public void revoke(UUID guardianId, UUID minorId) {
        consents.findByMinorIdAndGuardianIdAndRevokedAtIsNull(minorId, guardianId)
                .orElseThrow(() -> notFound("Consentimento não encontrado."))
                .revoke();
    }

    private static ResponseStatusException notFound(String message) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, message);
    }
}
