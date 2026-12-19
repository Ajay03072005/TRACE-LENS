package com.tracelens.entity.application;

import com.tracelens.entity.auth.Organization;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Hashed ingestion API key scoped to a single application and organization.
 */
@Entity
@Table(name = "application_api_keys")
public class ApplicationApiKey {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "application_id", nullable = false)
    private Application application;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organization_id", nullable = false)
    private Organization organization;

    @Column(name = "key_name", nullable = false, length = 120)
    private String keyName;

    @Column(name = "key_prefix", nullable = false, length = 24)
    private String keyPrefix;

    @Column(name = "key_hash", nullable = false, unique = true, length = 64)
    private String keyHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "key_status", nullable = false, length = 20)
    private ApiKeyStatus keyStatus;

    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "last_used_at")
    private Instant lastUsedAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ApplicationApiKey() {
    }

    public ApplicationApiKey(
            Application application,
            Organization organization,
            String keyName,
            String keyPrefix,
            String keyHash,
            Instant expiresAt
    ) {
        this.application = application;
        this.organization = organization;
        this.keyName = keyName;
        this.keyPrefix = keyPrefix;
        this.keyHash = keyHash;
        this.keyStatus = ApiKeyStatus.ACTIVE;
        this.expiresAt = expiresAt;
    }

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    public ApiKeyStatus resolveEffectiveStatus(Instant now) {
        if (revokedAt != null || keyStatus == ApiKeyStatus.REVOKED) {
            return ApiKeyStatus.REVOKED;
        }
        if (expiresAt != null && !expiresAt.isAfter(now)) {
            return ApiKeyStatus.EXPIRED;
        }
        return ApiKeyStatus.ACTIVE;
    }

    public void revoke(Instant now) {
        this.revokedAt = now;
        this.keyStatus = ApiKeyStatus.REVOKED;
    }

    public void markUsed(Instant now) {
        this.lastUsedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public Application getApplication() {
        return application;
    }

    public Organization getOrganization() {
        return organization;
    }

    public String getKeyName() {
        return keyName;
    }

    public String getKeyPrefix() {
        return keyPrefix;
    }

    public String getKeyHash() {
        return keyHash;
    }

    public ApiKeyStatus getKeyStatus() {
        return keyStatus;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getLastUsedAt() {
        return lastUsedAt;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
