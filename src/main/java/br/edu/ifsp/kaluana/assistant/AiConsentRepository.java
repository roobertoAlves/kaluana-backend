package br.edu.ifsp.kaluana.assistant;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AiConsentRepository extends JpaRepository<AiConsent, UUID> {
}
