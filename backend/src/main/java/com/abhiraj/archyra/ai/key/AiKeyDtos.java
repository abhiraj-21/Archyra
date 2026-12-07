package com.abhiraj.archyra.ai.key;

import java.time.Instant;

/** The request and response bodies of {@code /api/v1/ai}. No response ever carries a key or any part of one but {@code last4}. */
public final class AiKeyDtos {

	private AiKeyDtos() {
	}

	/**
	 * One provider a user may bring a key for. The frontend shows exactly these: no provider name or link is in its code.
	 *
	 * @param keyUrl       where to create a key (https, from the server's configuration)
	 * @param freeTierNote one short sentence about the provider's free tier or terms, or null
	 */
	public record ProviderView(String id, String displayName, String keyUrl, String defaultModel, String freeTierNote) {
	}

	/**
	 * The caller's key, without the key. When {@code configured} is false every other field is null.
	 *
	 * @param model the model the user chose, or null for the provider's default
	 */
	public record KeyView(boolean configured, String provider, String displayName, String last4, String model, KeyStatus status,
			Instant lastCheckedAt, Instant lastUsedAt) {

		static KeyView none() {
			return new KeyView(false, null, null, null, null, null, null, null);
		}
	}

	/** {@code PUT /ai/key}. The key is redacted in {@code toString}, so a log or an error that prints the request shows nothing. */
	public record SaveKeyRequest(String provider, String apiKey, String model) {

		@Override
		public String toString() {
			return "SaveKeyRequest[provider=" + provider + ", apiKey=[redacted], model=" + model + "]";
		}
	}

	/**
	 * One provider in the admin view: counts only, never key material.
	 *
	 * @param usersWithKey how many users have a key for this provider
	 * @param invalidKeys  how many of those keys the provider refused the last time
	 */
	public record AdminProviderView(String id, String displayName, String defaultModel, long usersWithKey, long invalidKeys) {
	}
}
