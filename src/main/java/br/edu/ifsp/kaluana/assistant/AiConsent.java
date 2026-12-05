package br.edu.ifsp.kaluana.assistant;

import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Consentimento específico para o uso da IA; vale até ser revogado. */
@Entity
@Table(name = "ai_consents")
public class AiConsent {

    public static final String CURRENT_VERSION = "v1";

    @Id
    @Column(name = "user_id")
    private UUID userId;

    @Column(nullable = false, length = 10)
    private String version;

    @Column(name = "consented_at", nullable = false)
    private OffsetDateTime consentedAt;

    @Column(name = "revoked_at")
    private OffsetDateTime revokedAt;

    protected AiConsent() {
    }

    public AiConsent(UUID userId) {
        this.userId = userId;
        grant();
    }

    public void grant() {
        this.version = CURRENT_VERSION;
        this.consentedAt = OffsetDateTime.now();
        this.revokedAt = null;
    }

    public void revoke() {
        this.revokedAt = OffsetDateTime.now();
    }

    public boolean isActive() {
        return revokedAt == null;
    }
}
