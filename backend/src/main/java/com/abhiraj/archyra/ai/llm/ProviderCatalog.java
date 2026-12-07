package com.abhiraj.archyra.ai.llm;

import java.net.URI;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import com.abhiraj.archyra.ai.AiProperties;
import com.abhiraj.archyra.ai.llm.ProviderSettings.Protocol;
import com.abhiraj.archyra.ai.llm.ProviderSettings.Validation;

import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.json.JsonMapper;

/**
 * The providers a user may bring a key for: every block {@code archyra.ai.providers.<id>.*}, read and checked once at
 * startup. A block that is broken (unknown protocol, no base URL or model, a key link that is not https, extra-body that
 * is not a JSON object) stops the application with a message that names the setting. Base URLs come only from here,
 * never from a user. Listed by display name.
 *
 * <p>There is no chain, no order and no failover any more: a question goes to the one provider the user chose, with the
 * user's key, and nowhere else.
 */
@Slf4j
@Component
public class ProviderCatalog {

	private static final String PREFIX = "archyra.ai.providers";
	private static final JsonMapper JSON = JsonMapper.builder().build();
	private static final String DEFAULT_VALIDATION_PATH = "/models";

	private final List<ProviderSettings> providers;

	ProviderCatalog(Environment environment, AiProperties properties) {
		Map<String, ProviderConfig> blocks = Binder.get(environment)
				.bind(PREFIX, Bindable.mapOf(String.class, ProviderConfig.class)).orElse(Map.of());
		this.providers = blocks.entrySet().stream()
				.filter(entry -> !Boolean.FALSE.equals(entry.getValue().enabled()))
				.map(entry -> resolve(entry.getKey().strip().toLowerCase(Locale.ROOT), entry.getValue(), properties))
				.sorted(Comparator.comparing(ProviderSettings::displayName, String.CASE_INSENSITIVE_ORDER))
				.toList();
		log.info("Ask AI providers a user may bring a key for: {}", providers.stream().map(ProviderSettings::id).toList());
	}

	/** Every provider a user may choose, by display name. */
	public List<ProviderSettings> all() {
		return providers;
	}

	public Optional<ProviderSettings> find(String id) {
		if (id == null) {
			return Optional.empty();
		}
		return providers.stream().filter(provider -> provider.id().equals(id)).findFirst();
	}

	/** The display name of a provider; the id itself when it is not (or no longer) configured. */
	public String displayName(String id) {
		if (id == null) {
			return null;
		}
		return find(id).map(ProviderSettings::displayName).orElse(id);
	}

	// ---- resolving -----------------------------------------------------------------------------

	private static ProviderSettings resolve(String id, ProviderConfig config, AiProperties properties) {
		Protocol protocol = protocol(id, config.protocol());
		String baseUrl = strip(config.baseUrl());
		if (!ProviderSettings.usableUrl(baseUrl)) {
			throw new IllegalStateException("Ask AI provider '" + id + "' needs an http(s) base-url (" + PREFIX + "." + id + ".base-url)");
		}
		String model = strip(config.model());
		if (model == null || model.isEmpty()) {
			throw new IllegalStateException("Ask AI provider '" + id + "' needs a default model (" + PREFIX + "." + id + ".model)");
		}
		String keyUrl = strip(config.keyUrl());
		if (keyUrl == null || !https(keyUrl)) {
			throw new IllegalStateException("Ask AI provider '" + id + "' needs an https key-url, the page where a user creates a key ("
					+ PREFIX + "." + id + ".key-url)");
		}
		if (protocol == Protocol.ANTHROPIC && (config.apiVersion() == null || config.apiVersion().isBlank())) {
			throw new IllegalStateException("Ask AI provider '" + id + "' speaks the Anthropic protocol and needs an api-version ("
					+ PREFIX + "." + id + ".api-version)");
		}
		int context = config.maxContextTokens() != null && config.maxContextTokens() > 0 ? config.maxContextTokens()
				: properties.answer().defaultMaxContextTokens();
		int output = config.maxOutputTokens() != null && config.maxOutputTokens() > 0 ? config.maxOutputTokens()
				: properties.answer().maxOutputTokens();
		String name = config.displayName() == null || config.displayName().isBlank() ? id : config.displayName().strip();
		String tokensField = config.maxTokensField() == null || config.maxTokensField().isBlank() ? "max_tokens" : config.maxTokensField().strip();
		if (!tokensField.equals("max_tokens") && !tokensField.equals("max_completion_tokens")) {
			throw new IllegalStateException("Ask AI provider '" + id + "' has an unknown max-tokens-field; use max_tokens or max_completion_tokens");
		}
		Validation validation = validation(id, config.validation());
		String validationPath = config.validationPath() == null || config.validationPath().isBlank() ? DEFAULT_VALIDATION_PATH
				: config.validationPath().strip();
		if (!validationPath.startsWith("/") || validationPath.contains("..") || validationPath.contains("//")) {
			throw new IllegalStateException("Ask AI provider '" + id + "' has a validation-path that is not a plain absolute path");
		}
		String note = config.freeTierNote() == null || config.freeTierNote().isBlank() ? null : config.freeTierNote().strip();
		return new ProviderSettings(id, name, protocol, baseUrl, model, context, output, tokensField,
				!Boolean.FALSE.equals(config.temperature()), strip(config.reasoningEffort()), extraBody(id, config.extraBody()),
				validation, validationPath, strip(config.apiVersion()), keyUrl, note);
	}

	private static Protocol protocol(String id, String value) {
		if (value == null || value.isBlank() || "openai".equalsIgnoreCase(value.strip())) {
			return Protocol.OPENAI;
		}
		if ("gemini".equalsIgnoreCase(value.strip())) {
			return Protocol.GEMINI;
		}
		if ("anthropic".equalsIgnoreCase(value.strip())) {
			return Protocol.ANTHROPIC;
		}
		throw new IllegalStateException("Ask AI provider '" + id + "' has an unknown protocol; use 'openai', 'gemini' or 'anthropic'");
	}

	private static Validation validation(String id, String value) {
		if (value == null || value.isBlank() || "models".equalsIgnoreCase(value.strip())) {
			return Validation.MODELS;
		}
		if ("completion".equalsIgnoreCase(value.strip())) {
			return Validation.COMPLETION;
		}
		throw new IllegalStateException("Ask AI provider '" + id + "' has an unknown validation; use 'models' or 'completion'");
	}

	private static boolean https(String url) {
		try {
			URI uri = URI.create(url);
			return "https".equals(uri.getScheme()) && uri.getHost() != null;
		}
		catch (IllegalArgumentException ex) {
			return false;
		}
	}

	@SuppressWarnings("unchecked")
	private static Map<String, Object> extraBody(String id, String json) {
		if (json == null || json.isBlank()) {
			return Map.of();
		}
		try {
			return JSON.readValue(json, Map.class);
		}
		catch (RuntimeException ex) {
			throw new IllegalStateException("Ask AI provider '" + id + "' has an extra-body that is not a JSON object");
		}
	}

	private static String strip(String value) {
		return value == null ? null : value.strip();
	}
}
