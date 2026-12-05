package br.edu.ifsp.kaluana.user;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import org.hibernate.annotations.SQLRestriction;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "users")
@SQLRestriction("deleted_at IS NULL")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(nullable = false, length = 255, unique = true)
    private String email;

    @Column(nullable = false, length = 255, name = "hash_password" )
    private String hashPassword;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private UserRole role;

    @Column(name = "support_type", length = 20)
    private String typeSupport;

    @Column(length = 30)
    private String nickname;

    @Column(name = "avatar_color", length = 7)
    private String avatarColor;

    @Column(name = "avatar_path", length = 80)
    private String avatarPath;

    @Column(name = "avatar_updated_at")
    private OffsetDateTime avatarUpdatedAt;

    @Column(name = "birth_date")
    private java.time.LocalDate birthDate;

    @Column(name = "email_verified", nullable = false)
    private boolean emailVerified;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @Column(name = "deleted_at")
    private OffsetDateTime deletedAt;

    protected User() {

    }
    public User(String name, String email, String hashPassword, UserRole role) {
        this.name = name;
        this.email = email;
        this.hashPassword = hashPassword;
        this.role = role;

    }

    @PrePersist
    void onCreate() {
       OffsetDateTime now = OffsetDateTime.now();
       this.createdAt = now;
       this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = OffsetDateTime.now();
    }

    public boolean isEmailVerified() {
        return emailVerified;
    }

    public void markEmailVerified() {
        this.emailVerified = true;
    }

    public UUID getId() {
        return id;
    }
    public String getName() {
        return name;
    }
    public String getEmail() {
        return email;
    }
    public String getHashPassword() {
        return hashPassword;
    }
    public UserRole getRole() {
        return role;
    }
    public String getTypeSupport() {
        return typeSupport;
    }
    public void setTypeSupport(String typeSupport) {
        this.typeSupport = typeSupport;
    }
    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }
    public String getNickname() {
        return nickname;
    }
    public String getAvatarColor() {
        return avatarColor;
    }

    public String getAvatarPath() {
        return avatarPath;
    }
    public OffsetDateTime getAvatarUpdatedAt() {
        return avatarUpdatedAt;
    }
    public java.time.LocalDate getBirthDate() {
        return birthDate;
    }

    public void changeAvatar(String path) {
        this.avatarPath = path;
        this.avatarUpdatedAt = OffsetDateTime.now();
    }

    public void removeAvatar() {
        this.avatarPath = null;
        this.avatarUpdatedAt = null;
    }

    /** birthDate nulo mantém o valor atual. */
    public void updateProfile(String name, String nickname, String avatarColor, java.time.LocalDate birthDate) {
        if (birthDate != null) {
            this.birthDate = birthDate;
        }
        this.name = name;
        this.nickname = nickname;
        this.avatarColor = avatarColor;
    }

    public void markDeleted() {
        this.deletedAt = OffsetDateTime.now();
    }
}
