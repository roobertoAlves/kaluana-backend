package br.edu.ifsp.kaluana.professional;

import java.time.OffsetDateTime;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Profissão e registro no conselho. O número fica salvo, sem validação automática. */
@Entity
@Table(name = "professional_profiles")
public class ProfessionalProfile {

    @Id
    @Column(name = "user_id")
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private Profession profession;

    @Column(name = "council_number", nullable = false, length = 20)
    private String councilNumber;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "council_uf", nullable = false, length = 2, columnDefinition = "char(2)")
    private String councilUf;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt = OffsetDateTime.now();

    protected ProfessionalProfile() {
    }

    public ProfessionalProfile(UUID userId, Profession profession, String councilNumber, String councilUf) {
        this.userId = userId;
        this.profession = profession;
        this.councilNumber = councilNumber;
        this.councilUf = councilUf;
    }

    public UUID getUserId() {
        return userId;
    }

    public Profession getProfession() {
        return profession;
    }

    public String getCouncilNumber() {
        return councilNumber;
    }

    public String getCouncilUf() {
        return councilUf;
    }
}
