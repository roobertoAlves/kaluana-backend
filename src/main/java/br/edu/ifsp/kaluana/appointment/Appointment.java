package br.edu.ifsp.kaluana.appointment;

import java.time.OffsetDateTime;
import java.util.UUID;

import org.hibernate.annotations.SQLRestriction;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

@Entity
@Table(name = "appointments")
@SQLRestriction("deleted_at IS NULL")
public class Appointment {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(nullable = false, length = 120)
    private String title;

    @Column(name = "professional_name", length = 120)
    private String professionalName;

    @Column(length = 160)
    private String location;

    @Column(name = "scheduled_at", nullable = false)
    private OffsetDateTime scheduledAt;

    @Column(name = "agenda_text", length = 2000)
    private String agendaText;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @Column(name = "deleted_at")
    private OffsetDateTime deletedAt;

    protected Appointment() {
    }

    public Appointment(UUID userId) {
        this.userId = userId;
    }

    @PrePersist
    void onCreate() {
        this.createdAt = OffsetDateTime.now();
        this.updatedAt = this.createdAt;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = OffsetDateTime.now();
    }

    public void describe(String title, String professionalName, String location, OffsetDateTime scheduledAt) {
        this.title = title;
        this.professionalName = professionalName;
        this.location = location;
        this.scheduledAt = scheduledAt;
    }

    public void shareAgenda(String text) {
        this.agendaText = text;
    }

    public String getAgendaText() {
        return agendaText;
    }

    public void markDeleted() {
        this.deletedAt = OffsetDateTime.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getTitle() {
        return title;
    }

    public String getProfessionalName() {
        return professionalName;
    }

    public String getLocation() {
        return location;
    }

    public OffsetDateTime getScheduledAt() {
        return scheduledAt;
    }
}
