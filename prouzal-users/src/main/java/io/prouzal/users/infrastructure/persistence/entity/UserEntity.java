package io.prouzal.users.infrastructure.persistence.entity;

import io.prouzal.users.domain.model.UserStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;

import java.time.Instant;

@Entity
@Table(name = "APP_USERS", uniqueConstraints = {
        @UniqueConstraint(name = "UK_APP_USERS_SUBJECT", columnNames = "EXTERNAL_SUBJECT"),
        @UniqueConstraint(name = "UK_APP_USERS_EMAIL", columnNames = "EMAIL")
})
public class UserEntity {

    @Id
    @Column(name = "ID", length = 36, nullable = false, updatable = false)
    private String id;

    @Column(name = "EXTERNAL_SUBJECT", length = 255, nullable = false, updatable = false)
    private String externalSubject;

    @Column(name = "EMAIL", length = 320, nullable = false)
    private String email;

    @Column(name = "DISPLAY_NAME", length = 160, nullable = false)
    private String displayName;

    @Enumerated(EnumType.STRING)
    @Column(name = "STATUS", length = 20, nullable = false)
    private UserStatus status;

    @Column(name = "CREATED_AT", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "UPDATED_AT", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(name = "VERSION", nullable = false)
    private long version;

    protected UserEntity() {
    }

    public UserEntity(String externalSubject, String email, String displayName, Instant now) {
        this.id = java.util.UUID.randomUUID().toString();
        this.externalSubject = externalSubject;
        this.email = email;
        this.displayName = displayName;
        this.status = UserStatus.ACTIVE;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void updateProfile(String email, String displayName, Instant now) {
        this.email = email;
        this.displayName = displayName;
        this.updatedAt = now;
    }

    public void updateEmail(String email, Instant now) {
        this.email = email;
        this.updatedAt = now;
    }

    public void changeStatus(UserStatus status, Instant now) {
        if (status == null) {
            throw new IllegalArgumentException("User status is required");
        }
        this.status = status;
        this.updatedAt = now;
    }

    public String getId() { return id; }
    public String getExternalSubject() { return externalSubject; }
    public String getEmail() { return email; }
    public String getDisplayName() { return displayName; }
    public UserStatus getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public long getVersion() { return version; }
}
