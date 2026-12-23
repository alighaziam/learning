package io.prouzal.catalog.infrastructure.persistence.entity;

import io.prouzal.catalog.domain.model.CourseStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "CATALOG_COURSES", uniqueConstraints =
        @UniqueConstraint(name = "UK_CATALOG_COURSES_SLUG", columnNames = "SLUG"))
public class CourseEntity {

    @Id
    @Column(name = "ID", length = 36, nullable = false, updatable = false)
    private String id;

    @Column(name = "TITLE", length = 180, nullable = false)
    private String title;

    @Column(name = "SLUG", length = 200, nullable = false)
    private String slug;

    @Column(name = "SUMMARY", length = 2000)
    private String summary;

    @Enumerated(EnumType.STRING)
    @Column(name = "STATUS", length = 20, nullable = false)
    private CourseStatus status;

    @Column(name = "CREATED_AT", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "UPDATED_AT", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(name = "VERSION", nullable = false)
    private long version;

    protected CourseEntity() {
    }

    public CourseEntity(String title, String slug, String summary, Instant now) {
        this.id = UUID.randomUUID().toString();
        this.title = title;
        this.slug = slug;
        this.summary = summary;
        this.status = CourseStatus.DRAFT;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void update(String title, String slug, String summary, Instant now) {
        if (status == CourseStatus.ARCHIVED) {
            throw new IllegalStateException("Archived courses cannot be edited");
        }
        this.title = title;
        this.slug = slug;
        this.summary = summary;
        this.updatedAt = now;
    }

    public void changeStatus(CourseStatus status, Instant now) {
        if (status == null) {
            throw new IllegalArgumentException("Course status is required");
        }
        if (this.status == CourseStatus.ARCHIVED && status != CourseStatus.ARCHIVED) {
            throw new IllegalStateException("Archived courses cannot be reactivated");
        }
        this.status = status;
        this.updatedAt = now;
    }

    public String getId() { return id; }
    public String getTitle() { return title; }
    public String getSlug() { return slug; }
    public String getSummary() { return summary; }
    public CourseStatus getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public long getVersion() { return version; }
}
