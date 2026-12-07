package com.abhiraj.archyra.ai.key;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.stereotype.Component;

import com.abhiraj.archyra.ai.llm.ApiKey;

/**
 * AES-256-GCM for the users' provider keys. Every record gets a fresh random 12-byte IV, and the user id and the provider
 * id are bound to the ciphertext as additional authenticated data, so a ciphertext copied to another user's row or
 * relabelled as another provider does not decrypt. The master secret is {@code AI_KEY_ENCRYPTION_SECRET}; each record keeps
 * the {@code key_version} of the secret that sealed it, so the secret can be rotated (see {@link AiKeyProperties}).
 *
 * <p>Startup fails with a clear message when the secret is missing, is not base64, is not exactly 32 bytes, or is obviously
 * weak (few distinct bytes). Nothing here logs or puts a secret, a key or a ciphertext in an exception message.
 */
@Component
public class KeyCipher {

	/** The current secret's variable, for messages. */
	static final String SECRET_VARIABLE = "AI_KEY_ENCRYPTION_SECRET";

	private static final String TRANSFORMATION = "AES/GCM/NoPadding";
	private static final int IV_BYTES = 12;
	private static final int TAG_BITS = 128;
	private static final int KEY_BYTES = 32;
	private static final int MIN_DISTINCT_BYTES = 16;
	private static final String AAD_PREFIX = "archyra:ai-user-key:";

	/** One sealed key: what goes into the row. */
	public record Sealed(byte[] ciphertext, byte[] iv, int version) {
	}

	/** A record that cannot be opened: tampered with, moved to another user or provider, or sealed by a secret we no longer have. */
	public static class UnreadableKeyException extends RuntimeException {

		UnreadableKeyException() {
			super("A stored API key could not be decrypted");
		}
	}

	private final SecureRandom random = new SecureRandom();
	private final Map<Integer, SecretKeySpec> secrets;
	private final int currentVersion;

	KeyCipher(AiKeyProperties properties) {
		this.currentVersion = properties.encryptionKeyVersion();
		Map<Integer, SecretKeySpec> all = new HashMap<>();
		all.put(currentVersion, key(properties.encryptionSecret(), SECRET_VARIABLE + " (archyra.ai.keys.encryption-secret)"));
		properties.retiredSecrets().forEach((version, secret) -> {
			if (version == null || version < 1) {
				throw new IllegalStateException("archyra.ai.keys.retired-secrets: a version must be 1 or more");
			}
			if (version == currentVersion) {
				throw new IllegalStateException("archyra.ai.keys.retired-secrets." + version
						+ " has the version of the current secret; give the current secret a higher encryption-key-version");
			}
			all.put(version, key(secret, "archyra.ai.keys.retired-secrets." + version));
		});
		this.secrets = Map.copyOf(all);
	}

	/** The version new records are sealed with. */
	public int currentVersion() {
		return currentVersion;
	}

	public Sealed seal(UUID userId, String providerId, ApiKey key) {
		byte[] iv = new byte[IV_BYTES];
		random.nextBytes(iv);
		try {
			Cipher cipher = Cipher.getInstance(TRANSFORMATION);
			cipher.init(Cipher.ENCRYPT_MODE, secrets.get(currentVersion), new GCMParameterSpec(TAG_BITS, iv));
			cipher.updateAAD(aad(userId, providerId));
			return new Sealed(cipher.doFinal(key.reveal().getBytes(StandardCharsets.UTF_8)), iv, currentVersion);
		}
		catch (GeneralSecurityException ex) {
			throw new IllegalStateException("Could not encrypt an API key (" + ex.getClass().getSimpleName() + ")");
		}
	}

	/**
	 * @throws UnreadableKeyException when the record fails authentication (tampered, or another user's or provider's) or its
	 *                                version is unknown
	 */
	public ApiKey open(UUID userId, String providerId, byte[] ciphertext, byte[] iv, int version) {
		SecretKeySpec secret = secrets.get(version);
		if (secret == null || iv == null || iv.length != IV_BYTES || ciphertext == null) {
			throw new UnreadableKeyException();
		}
		try {
			Cipher cipher = Cipher.getInstance(TRANSFORMATION);
			cipher.init(Cipher.DECRYPT_MODE, secret, new GCMParameterSpec(TAG_BITS, iv));
			cipher.updateAAD(aad(userId, providerId));
			return ApiKey.of(new String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8));
		}
		catch (GeneralSecurityException | IllegalArgumentException ex) {
			throw new UnreadableKeyException(); // never the cause: nothing about the record leaves this method
		}
	}

	private static byte[] aad(UUID userId, String providerId) {
		return (AAD_PREFIX + userId + ":" + providerId).getBytes(StandardCharsets.UTF_8);
	}

	private static SecretKeySpec key(String base64, String name) {
		String hint = " Set it to 32 random bytes in base64, for example: openssl rand -base64 32";
		if (base64 == null || base64.isBlank()) {
			throw new IllegalStateException(name + " is not set. Ask AI keys are stored encrypted and need it." + hint);
		}
		byte[] bytes;
		try {
			bytes = Base64.getDecoder().decode(base64.strip());
		}
		catch (IllegalArgumentException ex) {
			throw new IllegalStateException(name + " is not valid base64." + hint);
		}
		if (bytes.length != KEY_BYTES) {
			throw new IllegalStateException(name + " must decode to exactly " + KEY_BYTES + " bytes (AES-256)." + hint);
		}
		boolean[] seen = new boolean[256];
		int distinct = 0;
		for (byte b : bytes) {
			if (!seen[b & 0xff]) {
				seen[b & 0xff] = true;
				distinct++;
			}
		}
		if (distinct < MIN_DISTINCT_BYTES) {
			throw new IllegalStateException(name + " looks weak (too few distinct bytes): use random bytes, not a pattern." + hint);
		}
		return new SecretKeySpec(bytes, "AES");
	}
}
