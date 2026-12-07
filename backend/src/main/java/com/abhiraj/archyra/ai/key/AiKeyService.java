package com.abhiraj.archyra.ai.key;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.abhiraj.archyra.ai.key.AiKeyDtos.AdminProviderView;
import com.abhiraj.archyra.ai.key.AiKeyDtos.KeyView;
import com.abhiraj.archyra.ai.key.AiKeyDtos.ProviderView;
import com.abhiraj.archyra.ai.llm.ApiKey;
import com.abhiraj.archyra.ai.llm.ChatProvider;
import com.abhiraj.archyra.ai.llm.ProviderCatalog;
import com.abhiraj.archyra.ai.llm.ProviderClients;
import com.abhiraj.archyra.ai.llm.ProviderSettings;
import com.abhiraj.archyra.common.AccountDisabledException;
import com.abhiraj.archyra.common.AiRuleException;
import com.abhiraj.archyra.common.EmailNotVerifiedException;
import com.abhiraj.archyra.common.InvalidRequestException;
import com.abhiraj.archyra.user.User;
import com.abhiraj.archyra.user.UserService;

import lombok.extern.slf4j.Slf4j;

/**
 * "Bring your own key": each user's one AI provider key, encrypted at rest ({@link KeyCipher}), decrypted only inside the
 * request that uses it and only for its owner. The key is never returned (only provider, {@code last4}, model, status and
 * times), never logged, never put in an exception or a cache key. Saving checks the key with a cheap real call to its
 * provider first (no transaction is open during it) and stores nothing unless the provider accepted it. Only enabled,
 * verified accounts may use these operations; there is no way for anyone else, administrators included, to read a key.
 *
 * <p>Log lines carry the user id, the provider id and an outcome, nothing else.
 */
@Slf4j
@Service
public class AiKeyService {

	/** A key a person pastes: printable ASCII, no spaces. Nothing about the provider's own format is checked or revealed. */
	private static final Pattern KEY_CHARS = Pattern.compile("[\\x21-\\x7E]+");
	static final int KEY_MIN = 8;
	static final int KEY_MAX = 512;
	/** A model id: letters, digits and . _ : / @ + - (e.g. {@code openai/gpt-oss-120b}, {@code google/gemma-4-31b-it:free}). */
	private static final Pattern MODEL = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._:/@+-]{0,99}");

	/**
	 * The provider client of one request, built from the caller's decrypted key, and what is needed to report back on it.
	 *
	 * @param model the model that will answer (the user's choice or the provider's default)
	 */
	public record UserProvider(ChatProvider client, ProviderSettings settings, String model, Handle handle) {
	}

	/** Identifies the stored key a request used (its IV), so a later outcome only touches that key. Opaque outside. */
	public static final class Handle {

		private final UUID userId;
		private final byte[] iv;

		private Handle(UUID userId, byte[] iv) {
			this.userId = userId;
			this.iv = iv.clone();
		}

		@Override
		public String toString() {
			return "Handle[user=" + userId + "]";
		}
	}

	private final AiUserKeyRepository keys;
	private final KeyCipher cipher;
	private final ProviderCatalog catalog;
	private final ProviderClients clients;
	private final UserService users;
	private final TransactionTemplate transactions;
	private final Clock clock;

	AiKeyService(AiUserKeyRepository keys, KeyCipher cipher, ProviderCatalog catalog, ProviderClients clients, UserService users,
			TransactionTemplate transactions, Clock clock) {
		this.keys = keys;
		this.cipher = cipher;
		this.catalog = catalog;
		this.clients = clients;
		this.users = users;
		this.transactions = transactions;
		this.clock = clock;
	}

	// ---- the user's own key ------------------------------------------------------------------

	public List<ProviderView> providers() {
		return catalog.all().stream()
				.map(p -> new ProviderView(p.id(), p.displayName(), p.keyUrl(), p.defaultModel(), p.freeTierNote())).toList();
	}

	@Transactional(readOnly = true)
	public KeyView describe(UUID userId) {
		requireActive(userId);
		return keys.findByUserId(userId).map(this::view).orElseGet(KeyView::none);
	}

	/**
	 * Checks the key with its provider, then stores it (replacing any key the user had). Nothing is stored when the provider
	 * refuses it ({@code 400 INVALID_API_KEY}), refuses the model ({@code 400 INVALID_MODEL}) or cannot be reached
	 * ({@code 502 PROVIDER_UNREACHABLE}).
	 */
	public KeyView save(UUID userId, String providerId, String rawKey, String rawModel) {
		requireActive(userId);
		ProviderSettings provider = catalog.find(providerId == null ? null : providerId.strip())
				.orElseThrow(() -> new InvalidRequestException("provider is not one of the supported providers"));
		ApiKey key = validKey(rawKey);
		String model = validModel(rawModel);
		switch (clients.check(provider, key, model == null ? provider.defaultModel() : model)) {
			case VALID -> {
			}
			case INVALID -> {
				log.info("AI key of user {} for {} refused by the provider; nothing saved", userId, provider.id());
				throw AiRuleException.invalidApiKey();
			}
			case MODEL_REJECTED -> {
				log.info("AI key of user {} for {}: the provider refused the model; nothing saved", userId, provider.id());
				throw AiRuleException.invalidModel();
			}
			case UNREACHABLE -> {
				log.info("AI key of user {} for {} could not be checked (provider unreachable); nothing saved", userId, provider.id());
				throw AiRuleException.providerUnreachable();
			}
		}
		KeyCipher.Sealed sealed = cipher.seal(userId, provider.id(), key);
		Instant now = clock.instant();
		transactions.executeWithoutResult(status -> keys.upsert(UUID.randomUUID(), userId, provider.id(), sealed.ciphertext(), sealed.iv(),
				sealed.version(), key.last4(), model, now));
		log.info("AI key of user {} saved for {}", userId, provider.id());
		return describe(userId);
	}

	/** Checks the stored key again and records the outcome; {@code 502 PROVIDER_UNREACHABLE} changes nothing. */
	public KeyView test(UUID userId) {
		requireActive(userId);
		AiUserKey row = keys.findByUserId(userId).orElseThrow(AiRuleException::keyRequired);
		ProviderSettings provider = catalog.find(row.getProvider()).orElseThrow(AiRuleException::keyRejected);
		ApiKey key = open(row);
		ProviderClients.Check check = clients.check(provider, key, row.getModel() == null ? provider.defaultModel() : row.getModel());
		if (check == ProviderClients.Check.UNREACHABLE) {
			throw AiRuleException.providerUnreachable();
		}
		KeyStatus status = check == ProviderClients.Check.VALID ? KeyStatus.VALID : KeyStatus.INVALID;
		transactions.executeWithoutResult(tx -> keys.markChecked(userId, row.getIv(), status.name(), clock.instant()));
		log.info("AI key of user {} for {} tested: {}", userId, provider.id(), status);
		return describe(userId);
	}

	@Transactional
	public void delete(UUID userId) {
		requireActive(userId);
		if (keys.deleteByUser(userId) > 0) {
			log.info("AI key of user {} deleted", userId);
		}
	}

	// ---- chat --------------------------------------------------------------------------------

	/**
	 * The caller's provider client for one question, built from the decrypted key. Nothing is sent anywhere here.
	 *
	 * @throws AiRuleException {@code AI_KEY_REQUIRED} without a key, {@code AI_KEY_REJECTED} for a key the provider refused
	 *                         last time (or one that can no longer be read, or whose provider was removed)
	 */
	public UserProvider forChat(UUID userId) {
		AiUserKey row = keys.findByUserId(userId).orElseThrow(AiRuleException::keyRequired);
		if (row.getStatus() == KeyStatus.INVALID) {
			throw AiRuleException.keyRejected();
		}
		ProviderSettings provider = catalog.find(row.getProvider()).orElseThrow(AiRuleException::keyRejected);
		ApiKey key = open(row);
		byte[] iv = row.getIv();
		if (row.getKeyVersion() != cipher.currentVersion()) {
			iv = reseal(row, key);
		}
		String model = row.getModel() == null ? provider.defaultModel() : row.getModel();
		return new UserProvider(clients.forUser(provider, key, model), provider, model, new Handle(userId, iv));
	}

	/** The provider refused the key during a question (401/403): it is marked INVALID until the user fixes it. */
	public void rejected(Handle handle) {
		transactions.executeWithoutResult(tx -> keys.markChecked(handle.userId, handle.iv, KeyStatus.INVALID.name(), clock.instant()));
		log.info("AI key of user {} refused by its provider during a question; marked INVALID", handle.userId);
	}

	/** A question was answered with the key. Never throws: the answer is what matters. */
	public void used(Handle handle) {
		try {
			transactions.executeWithoutResult(tx -> keys.markUsed(handle.userId, handle.iv, clock.instant()));
		}
		catch (RuntimeException ex) {
			log.warn("Could not record the use of the AI key of user {} ({})", handle.userId, ex.getClass().getSimpleName());
		}
	}

	// ---- account deletion and admin ----------------------------------------------------------

	/** Part of the account deletion: in the caller's transaction, removes the user's key. */
	@Transactional(propagation = Propagation.MANDATORY)
	public void deleteAllOf(UUID userId) {
		keys.deleteByUser(userId);
	}

	/** Every supported provider with how many users have a key for it and how many of those are INVALID. Counts only. */
	@Transactional(readOnly = true)
	public List<AdminProviderView> adminView() {
		Map<String, AiUserKeyRepository.ProviderCount> counts = keys.countByProvider().stream()
				.collect(Collectors.toMap(AiUserKeyRepository.ProviderCount::getProvider, Function.identity()));
		return catalog.all().stream().map(p -> {
			AiUserKeyRepository.ProviderCount count = counts.get(p.id());
			return new AdminProviderView(p.id(), p.displayName(), p.defaultModel(), count == null ? 0 : count.getTotal(),
					count == null ? 0 : count.getInvalid());
		}).toList();
	}

	// ---- helpers -----------------------------------------------------------------------------

	private ApiKey open(AiUserKey row) {
		try {
			return cipher.open(row.getUserId(), row.getProvider(), row.getCiphertext(), row.getIv(), row.getKeyVersion());
		}
		catch (KeyCipher.UnreadableKeyException ex) {
			log.error("The AI key of user {} cannot be decrypted (wrong secret, unknown key version or a tampered row); the user must save it again",
					row.getUserId());
			throw AiRuleException.keyRejected();
		}
	}

	/** Re-encrypts a key sealed by a retired secret with the current one; returns the IV now stored (the old one if another request won). */
	private byte[] reseal(AiUserKey row, ApiKey key) {
		KeyCipher.Sealed sealed = cipher.seal(row.getUserId(), row.getProvider(), key);
		Integer updated = transactions.execute(tx -> keys.reseal(row.getUserId(), row.getIv(), sealed.ciphertext(), sealed.iv(), sealed.version()));
		if (updated != null && updated == 1) {
			log.info("AI key of user {} re-encrypted with key version {}", row.getUserId(), sealed.version());
			return sealed.iv();
		}
		return row.getIv();
	}

	private KeyView view(AiUserKey row) {
		return new KeyView(true, row.getProvider(), catalog.displayName(row.getProvider()), row.getLast4(), row.getModel(), row.getStatus(),
				row.getLastCheckedAt(), row.getLastUsedAt());
	}

	private static ApiKey validKey(String raw) {
		String key = raw == null ? "" : raw.strip();
		if (key.length() < KEY_MIN || key.length() > KEY_MAX || !KEY_CHARS.matcher(key).matches()) {
			throw new InvalidRequestException("apiKey must be " + KEY_MIN + " to " + KEY_MAX + " printable characters without spaces");
		}
		return ApiKey.of(key);
	}

	private static String validModel(String raw) {
		if (raw == null || raw.isBlank()) {
			return null;
		}
		String model = raw.strip();
		if (!MODEL.matcher(model).matches()) {
			throw new InvalidRequestException("model must be up to 100 letters, digits or . _ : / @ + -, starting with a letter or digit");
		}
		return model;
	}

	/** Enabled and verified, read from the database (a token alone is not enough). */
	private void requireActive(UUID userId) {
		User user = users.findById(userId).orElseThrow(AccountDisabledException::new);
		if (!user.isEnabled()) {
			throw new AccountDisabledException();
		}
		if (!user.isEmailVerified()) {
			throw new EmailNotVerifiedException();
		}
	}
}
