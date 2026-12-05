package br.edu.ifsp.kaluana.guardian;

import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "guardian_consents")
public class GuardianConsent {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "minor_id", nullable = false, updatable = false)
    private UUID minorId;

    @Column(name = "guardian_id", nullable = false, updatable = false)
    private UUID guardianId;

    @Column(name = "given_at", nullable = false, updatable = false)
    private OffsetDateTime givenAt = OffsetDateTime.now();

    @Column(name = "revoked_at")
    private OffsetDateTime revokedAt;

    protected GuardianConsent() {
    }

    public GuardianConsent(UUID minorId, UUID guardianId) {
        this.minorId = minorId;
        this.guardianId = guardianId;
    }

    public void revoke() {
        this.revokedAt = OffsetDateTime.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getMinorId() {
        return minorId;
    }

    public UUID getGuardianId() {
        return guardianId;
    }

    public OffsetDateTime getRevokedAt() {
        return revokedAt;
    }
}
