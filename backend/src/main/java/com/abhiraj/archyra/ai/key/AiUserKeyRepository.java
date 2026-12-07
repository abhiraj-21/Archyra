package com.abhiraj.archyra.ai.key;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Package-private: the rest of the application goes through {@link AiKeyService}. A row's {@code iv} is new on every save
 * and every re-encryption, so the updates that follow a check or a use match on it: a key replaced in between is never
 * marked or touched by a decision about the old one.
 */
interface AiUserKeyRepository extends JpaRepository<AiUserKey, UUID> {

	Optional<AiUserKey> findByUserId(UUID userId);

	/** One key per user: a new key replaces the old one in place (same row), with its new ciphertext, IV and status VALID. */
	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query(value = """
			insert into ai_user_keys (id, user_id, provider, ciphertext, iv, key_version, last4, model, status, created_at, updated_at,
				last_checked_at, last_used_at)
			values (:id, :userId, :provider, :ciphertext, :iv, :version, :last4, :model, 'VALID', :now, :now, :now, null)
			on conflict (user_id) do update set provider = excluded.provider, ciphertext = excluded.ciphertext, iv = excluded.iv,
				key_version = excluded.key_version, last4 = excluded.last4, model = excluded.model, status = 'VALID',
				updated_at = excluded.updated_at, last_checked_at = excluded.last_checked_at, last_used_at = null
			""", nativeQuery = true)
	int upsert(@Param("id") UUID id, @Param("userId") UUID userId, @Param("provider") String provider,
			@Param("ciphertext") byte[] ciphertext, @Param("iv") byte[] iv, @Param("version") int version, @Param("last4") String last4,
			@Param("model") String model, @Param("now") Instant now);

	/** The outcome of a check of the key that is still stored. */
	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query(value = "update ai_user_keys set status = :status, last_checked_at = :now where user_id = :userId and iv = :iv", nativeQuery = true)
	int markChecked(@Param("userId") UUID userId, @Param("iv") byte[] iv, @Param("status") String status, @Param("now") Instant now);

	/** A question was answered with this key. */
	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query(value = "update ai_user_keys set last_used_at = :now, status = 'VALID' where user_id = :userId and iv = :iv", nativeQuery = true)
	int markUsed(@Param("userId") UUID userId, @Param("iv") byte[] iv, @Param("now") Instant now);

	/** Re-encrypted with the current secret (rotation); only if nothing replaced it meanwhile. */
	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query(value = """
			update ai_user_keys set ciphertext = :ciphertext, iv = :newIv, key_version = :version
			where user_id = :userId and iv = :oldIv
			""", nativeQuery = true)
	int reseal(@Param("userId") UUID userId, @Param("oldIv") byte[] oldIv, @Param("ciphertext") byte[] ciphertext,
			@Param("newIv") byte[] newIv, @Param("version") int version);

	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query("delete from AiUserKey k where k.userId = :userId")
	int deleteByUser(@Param("userId") UUID userId);

	/** For the admin view: per provider, how many users have a key and how many of those are INVALID. Counts only. */
	@Query("select k.provider as provider, count(k) as total, sum(case when k.status = com.abhiraj.archyra.ai.key.KeyStatus.INVALID then 1 else 0 end) as invalid "
			+ "from AiUserKey k group by k.provider")
	List<ProviderCount> countByProvider();

	interface ProviderCount {
		String getProvider();

		long getTotal();

		long getInvalid();
	}
}
