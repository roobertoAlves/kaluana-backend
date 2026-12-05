package br.edu.ifsp.kaluana.assistant;

import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "ai_suggestions")
public class AiSuggestion {

    public enum Type {
        AGENDA_REVIEW("OPEN_AGENDA"),
        BRING_ITEMS("OPEN_APPOINTMENT"),
        BREAK_TASK("OPEN_CHECKLIST");

        private final String action;

        Type(String action) {
            this.action = action;
        }

        public String action() {
            return action;
        }
    }

    public enum Status {
        PENDING,
        ACCEPTED,
        DISMISSED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private Type type;

    @Column(name = "ref_id", nullable = false, updatable = false)
    private UUID refId;

    @Column(nullable = false, length = 200, updatable = false)
    private String message;

    @Column(name = "dedupe_key", nullable = false, length = 80, updatable = false)
    private String dedupeKey;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 9)
    private Status status = Status.PENDING;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "resolved_at")
    private OffsetDateTime resolvedAt;

    protected AiSuggestion() {
    }

    public AiSuggestion(UUID userId, Type type, UUID refId, String message, String dedupeKey, OffsetDateTime now) {
        this.userId = userId;
        this.type = type;
        this.refId = refId;
        this.message = message.length() > 200 ? message.substring(0, 200) : message;
        this.dedupeKey = dedupeKey;
        this.createdAt = now;
    }

    public void resolve(Status status, OffsetDateTime now) {
        this.status = status;
        this.resolvedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public Type getType() {
        return type;
    }

    public UUID getRefId() {
        return refId;
    }

    public String getMessage() {
        return message;
    }

    public String getDedupeKey() {
        return dedupeKey;
    }

    public Status getStatus() {
        return status;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }
}
