package br.edu.ifsp.kaluana.assistant;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AiConsentService {

    public static final String REQUIRED_MESSAGE =
            "Para usar a IA, aceite o termo de consentimento nas configurações. Ela fica desligada até lá.";

    private final AiConsentRepository repository;

    public AiConsentService(AiConsentRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public boolean isActive(UUID userId) {
        return repository.findById(userId).map(AiConsent::isActive).orElse(false);
    }

    /** Sem consentimento ativo, nenhuma chamada à IA acontece. */
    @Transactional(readOnly = true)
    public void require(UUID userId) {
        if (!isActive(userId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, REQUIRED_MESSAGE);
        }
    }

    @Transactional
    public void grant(UUID userId) {
        repository.findById(userId).ifPresentOrElse(AiConsent::grant, () -> repository.save(new AiConsent(userId)));
    }

    /** Revogar desliga na hora. */
    @Transactional
    public void revoke(UUID userId) {
        repository.findById(userId).ifPresent(AiConsent::revoke);
    }
}
