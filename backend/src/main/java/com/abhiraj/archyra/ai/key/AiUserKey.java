package com.abhiraj.archyra.ai.key;

import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.Check;
import org.hibernate.annotations.DynamicUpdate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * A user's own AI provider key ({@code ai_user_keys}), at most one per user. The key itself is only ever stored as
 * AES-256-GCM {@code ciphertext} with its {@code iv} and the {@code key_version} of the secret that sealed it
 * ({@link KeyCipher}); {@code last4} is the only clear-text fragment. The user is a plain id with no foreign key, like the
 * other features. No {@code toString}: nothing of a row is ever printed. Rows are written with guarded native statements in
 * {@link AiUserKeyRepository}; the entity defines the table and is read.
 */
@Entity
@DynamicUpdate
@Table(name = "ai_user_keys", uniqueConstraints = @UniqueConstraint(name = "uk_ai_user_keys_user", columnNames = "user_id"))
@Check(name = "ck_ai_user_keys_status", constraints = "status in ('VALID', 'INVALID')")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AiUserKey {

	@Id
	private UUID id;

	@Column(name = "user_id", nullable = false, updatable = false)
	private UUID userId;

	/** A provider id of the catalog, free-form like {@code chat_messages.provider}. */
	@Column(nullable = false, length = 40)
	private String provider;

	@Column(nullable = false)
	private byte[] ciphertext;

	@Column(nullable = false, length = 12)
	private byte[] iv;

	@Column(name = "key_version", nullable = false)
	private int keyVersion;

	@Column(nullable = false, length = 4)
	private String last4;

	/** The model the user chose; null means the provider's default. */
	@Column(length = 100)
	private String model;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 10)
	private KeyStatus status;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@Column(name = "last_checked_at")
	private Instant lastCheckedAt;

	@Column(name = "last_used_at")
	private Instant lastUsedAt;
}
