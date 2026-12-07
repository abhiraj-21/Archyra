package com.abhiraj.archyra.ai.key;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

import com.abhiraj.archyra.ai.llm.ApiKey;

/** AES-256-GCM of the users' provider keys: round trip, tamper and AAD detection, rotation, and startup refusing a bad secret. */
class KeyCipherTest {

	private static final String SECRET = secret(1);
	private static final String OTHER_SECRET = secret(101);
	private static final UUID ALICE = UUID.fromString("00000000-0000-0000-0000-00000000000a");
	private static final UUID BOB = UUID.fromString("00000000-0000-0000-0000-00000000000b");
	private static final String KEY = "sk-test-0123456789abcdefXYZ";

	/** base64 of 32 distinct bytes starting at {@code start}. */
	private static String secret(int start) {
		byte[] bytes = new byte[32];
		for (int i = 0; i < bytes.length; i++) {
			bytes[i] = (byte) (start + i);
		}
		return Base64.getEncoder().encodeToString(bytes);
	}

	private static KeyCipher cipher(String secret, int version, Map<Integer, String> retired) {
		return new KeyCipher(new AiKeyProperties(secret, version, retired));
	}

	@Test
	void aSealedKeyOpensForTheSameUserAndProviderAndTheCiphertextHidesIt() {
		KeyCipher cipher = cipher(SECRET, 1, Map.of());

		KeyCipher.Sealed sealed = cipher.seal(ALICE, "openai", ApiKey.of(KEY));

		assertThat(sealed.iv()).hasSize(12);
		assertThat(sealed.version()).isEqualTo(1);
		assertThat(new String(sealed.ciphertext(), StandardCharsets.ISO_8859_1)).doesNotContain(KEY).doesNotContain("0123456789");
		assertThat(cipher.open(ALICE, "openai", sealed.ciphertext(), sealed.iv(), 1).reveal()).isEqualTo(KEY);
	}

	@Test
	void everySealGetsAFreshIv() {
		KeyCipher cipher = cipher(SECRET, 1, Map.of());

		KeyCipher.Sealed first = cipher.seal(ALICE, "openai", ApiKey.of(KEY));
		KeyCipher.Sealed second = cipher.seal(ALICE, "openai", ApiKey.of(KEY));

		assertThat(first.iv()).isNotEqualTo(second.iv());
		assertThat(first.ciphertext()).isNotEqualTo(second.ciphertext());
	}

	@Test
	void aTamperedCiphertextOrIvIsRefused() {
		KeyCipher cipher = cipher(SECRET, 1, Map.of());
		KeyCipher.Sealed sealed = cipher.seal(ALICE, "openai", ApiKey.of(KEY));
		byte[] ciphertext = sealed.ciphertext().clone();
		ciphertext[0] ^= 1;
		byte[] iv = sealed.iv().clone();
		iv[3] ^= 1;

		assertThatThrownBy(() -> cipher.open(ALICE, "openai", ciphertext, sealed.iv(), 1)).isInstanceOf(KeyCipher.UnreadableKeyException.class)
				.hasMessageNotContaining(KEY);
		assertThatThrownBy(() -> cipher.open(ALICE, "openai", sealed.ciphertext(), iv, 1)).isInstanceOf(KeyCipher.UnreadableKeyException.class);
	}

	@Test
	void aCiphertextMovedToAnotherUserOrRelabelledAsAnotherProviderDoesNotOpen() {
		KeyCipher cipher = cipher(SECRET, 1, Map.of());
		KeyCipher.Sealed sealed = cipher.seal(ALICE, "openai", ApiKey.of(KEY));

		assertThatThrownBy(() -> cipher.open(BOB, "openai", sealed.ciphertext(), sealed.iv(), 1))
				.isInstanceOf(KeyCipher.UnreadableKeyException.class);
		assertThatThrownBy(() -> cipher.open(ALICE, "anthropic", sealed.ciphertext(), sealed.iv(), 1))
				.isInstanceOf(KeyCipher.UnreadableKeyException.class);
	}

	@Test
	void anotherSecretCannotOpenIt() {
		KeyCipher.Sealed sealed = cipher(SECRET, 1, Map.of()).seal(ALICE, "openai", ApiKey.of(KEY));

		assertThatThrownBy(() -> cipher(OTHER_SECRET, 1, Map.of()).open(ALICE, "openai", sealed.ciphertext(), sealed.iv(), 1))
				.isInstanceOf(KeyCipher.UnreadableKeyException.class);
	}

	@Test
	void rotationKeepsOldRecordsReadableThroughTheirVersionAndSealsNewOnesWithTheNewSecret() {
		KeyCipher.Sealed old = cipher(SECRET, 1, Map.of()).seal(ALICE, "openai", ApiKey.of(KEY));
		KeyCipher rotated = cipher(OTHER_SECRET, 2, Map.of(1, SECRET));

		assertThat(rotated.open(ALICE, "openai", old.ciphertext(), old.iv(), 1).reveal()).isEqualTo(KEY);
		KeyCipher.Sealed fresh = rotated.seal(ALICE, "openai", ApiKey.of(KEY));
		assertThat(fresh.version()).isEqualTo(2);
		assertThat(rotated.open(ALICE, "openai", fresh.ciphertext(), fresh.iv(), 2).reveal()).isEqualTo(KEY);
		// a version the configuration no longer has cannot be read
		assertThatThrownBy(() -> cipher(OTHER_SECRET, 2, Map.of()).open(ALICE, "openai", old.ciphertext(), old.iv(), 1))
				.isInstanceOf(KeyCipher.UnreadableKeyException.class);
	}

	@Test
	void aMissingNonBase64ShortOrWeakSecretIsRefusedWithAClearMessage() {
		assertThatThrownBy(() -> cipher(null, 1, Map.of())).hasMessageContaining("AI_KEY_ENCRYPTION_SECRET").hasMessageContaining("not set");
		assertThatThrownBy(() -> cipher("   ", 1, Map.of())).hasMessageContaining("not set");
		assertThatThrownBy(() -> cipher("not base64 at all!", 1, Map.of())).hasMessageContaining("base64");
		assertThatThrownBy(() -> cipher(Base64.getEncoder().encodeToString(new byte[16]), 1, Map.of())).hasMessageContaining("32 bytes");
		assertThatThrownBy(() -> cipher(Base64.getEncoder().encodeToString(new byte[32]), 1, Map.of())).hasMessageContaining("weak");
		assertThatThrownBy(() -> cipher(SECRET, 2, Map.of(2, OTHER_SECRET))).hasMessageContaining("version of the current secret");
	}

	@Configuration(proxyBeanMethods = false)
	@EnableConfigurationProperties(AiKeyProperties.class)
	@Import(KeyCipher.class)
	static class CipherOnly {
	}

	@Test
	void theApplicationContextDoesNotStartWithoutAGoodSecret() {
		ApplicationContextRunner runner = new ApplicationContextRunner().withUserConfiguration(CipherOnly.class);

		runner.run(context -> assertThat(context).hasFailed().getFailure().rootCause().hasMessageContaining("AI_KEY_ENCRYPTION_SECRET"));
		runner.withPropertyValues("archyra.ai.keys.encryption-secret=" + Base64.getEncoder().encodeToString(new byte[32]))
				.run(context -> assertThat(context).hasFailed().getFailure().rootCause().hasMessageContaining("weak"));
		runner.withPropertyValues("archyra.ai.keys.encryption-secret=" + SECRET)
				.run(context -> assertThat(context).hasNotFailed().hasSingleBean(KeyCipher.class));
	}

	@Test
	void anApiKeyNeverPrintsItself() {
		ApiKey key = ApiKey.of(KEY);

		assertThat(key.toString()).isEqualTo("[redacted]");
		assertThat(String.valueOf(key)).doesNotContain("sk-test");
		assertThat(key.last4()).isEqualTo("fXYZ");
		assertThat(new AiKeyDtos.SaveKeyRequest("openai", KEY, null).toString()).doesNotContain(KEY);
		assertThat(new AiKeyProperties(SECRET, 1, Map.of(0, OTHER_SECRET)).toString()).doesNotContain(SECRET).doesNotContain(OTHER_SECRET);
	}
}
