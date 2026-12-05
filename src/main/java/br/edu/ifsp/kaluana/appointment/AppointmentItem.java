package br.edu.ifsp.kaluana.appointment;

import java.time.OffsetDateTime;
import java.util.UUID;

import org.hibernate.annotations.SQLRestriction;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

@Entity
@Table(name = "appointment_items")
@SQLRestriction("deleted_at IS NULL")
public class AppointmentItem {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "appointment_id", nullable = false, updatable = false)
    private UUID appointmentId;

    @Column(nullable = false, length = 200)
    private String text;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 4, updatable = false)
    private ItemOrigin origin = ItemOrigin.USER;

    @Column(nullable = false)
    private boolean done;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "deleted_at")
    private OffsetDateTime deletedAt;

    protected AppointmentItem() {
    }

    public AppointmentItem(UUID appointmentId, String text, ItemOrigin origin) {
        this.appointmentId = appointmentId;
        this.text = text;
        this.origin = origin;
    }

    @PrePersist
    void onCreate() {
        this.createdAt = OffsetDateTime.now();
    }

    public void update(String text, boolean done) {
        this.text = text;
        this.done = done;
    }

    public void markDeleted() {
        this.deletedAt = OffsetDateTime.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getAppointmentId() {
        return appointmentId;
    }

    public String getText() {
        return text;
    }

    public ItemOrigin getOrigin() {
        return origin;
    }

    public boolean isDone() {
        return done;
    }
}
