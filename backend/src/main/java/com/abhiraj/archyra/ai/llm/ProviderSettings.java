package com.abhiraj.archyra.ai.llm;

import java.net.URI;
import java.util.Map;

/**
 * One provider a user may choose, resolved and checked. Holds no key: the key is the user's and arrives per request as an
 * {@link ApiKey}. Nothing here is secret.
 */
public record ProviderSettings(String id, String displayName, Protocol protocol, String baseUrl, String defaultModel,
		int maxContextTokens, int maxOutputTokens, String maxTokensField, boolean sendTemperature, String reasoningEffort,
		Map<String, Object> extraBody, Validation validation, String validationPath, String apiVersion, String keyUrl,
		String freeTierNote) {

	public enum Protocol {
		OPENAI, GEMINI, ANTHROPIC
	}

	public enum Validation {
		/** A GET of the model list (or another authenticated read): free, and a wrong key is a 401/403. */
		MODELS,
		/** A one-line completion: for providers whose model list answers without a key. Costs the user a few tokens. */
		COMPLETION
	}

	public ProviderSettings {
		extraBody = Map.copyOf(extraBody);
	}

	/** The base URL without a trailing slash. */
	public String base() {
		return baseUrl.strip().replaceAll("/+$", "");
	}

	/** An http(s) URL with a host and no empty path segment. */
	static boolean usableUrl(String url) {
		if (url == null || url.isBlank()) {
			return false;
		}
		try {
			URI uri = URI.create(url.trim());
			boolean http = "http".equals(uri.getScheme()) || "https".equals(uri.getScheme());
			return http && uri.getHost() != null && (uri.getPath() == null || !uri.getPath().contains("//"));
		}
		catch (IllegalArgumentException ex) {
			return false;
		}
	}
}
