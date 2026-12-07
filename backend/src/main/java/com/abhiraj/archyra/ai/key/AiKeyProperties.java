package com.abhiraj.archyra.ai.key;

import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.Min;

/**
 * How the users' provider keys are encrypted ({@code archyra.ai.keys.*}). The secrets are checked by {@link KeyCipher} at
 * startup (a missing or weak one stops the application); nothing here is ever printed.
 *
 * @param encryptionSecret     the master secret: base64 of 32 random bytes ({@code AI_KEY_ENCRYPTION_SECRET}); required
 * @param encryptionKeyVersion the version number of {@code encryptionSecret}, stored with every key it encrypts
 *                             ({@code AI_KEY_ENCRYPTION_KEY_VERSION}, default 1). To rotate: move the old secret to
 *                             {@code retired-secrets.<its version>}, set a new secret and a higher version; keys are
 *                             re-encrypted with the new one the next time they are used
 * @param retiredSecrets       earlier secrets by version, only to read keys that still carry that version
 */
@Validated
@ConfigurationProperties(prefix = "archyra.ai.keys")
public record AiKeyProperties(String encryptionSecret, @DefaultValue("1") @Min(1) int encryptionKeyVersion,
		@DefaultValue Map<Integer, String> retiredSecrets) {

	public AiKeyProperties {
		retiredSecrets = retiredSecrets == null ? Map.of() : Map.copyOf(retiredSecrets);
	}

	@Override
	public String toString() {
		return "AiKeyProperties[encryptionSecret=<redacted>, encryptionKeyVersion=" + encryptionKeyVersion + ", retiredSecrets="
				+ retiredSecrets.keySet() + "]";
	}
}
