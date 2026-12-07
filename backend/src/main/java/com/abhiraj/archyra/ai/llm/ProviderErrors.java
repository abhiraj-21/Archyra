package com.abhiraj.archyra.ai.llm;

import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.TimeoutException;

import com.abhiraj.archyra.ai.llm.ProviderException.Kind;
import com.google.genai.errors.ApiException;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Turns what the HTTP layer and the Gemini SDK throw into a {@link ProviderException}, looking through the wrappers around
 * it. Reads status codes, the {@code Retry-After} header and, for an error that may mean "out of credit", the error
 * <i>code</i> of the body, compared with a fixed list and then dropped: a body is never logged, kept or put in a message.
 */
final class ProviderErrors {

	private static final JsonMapper JSON = JsonMapper.builder().build();
	private static final int MAX_ERROR_BYTES = 16 * 1024;

	/**
	 * Error codes and types that mean the account behind the key has no credit or quota left (OpenAI's
	 * {@code insufficient_quota} and {@code credit_balance_exhausted}, Anthropic's monthly spend cap
	 * {@code enforced_spend_limit_reached}, billing errors of the OpenAI-compatible providers).
	 */
	private static final Set<String> QUOTA_CODES = Set.of("insufficient_quota", "credit_balance_exhausted",
			"enforced_spend_limit_reached", "billing_hard_limit_reached", "billing_error", "insufficient_credits",
			"payment_required", "quota_exceeded");

	private ProviderErrors() {
	}

	static ProviderException classify(String provider, Throwable failure) {
		for (Throwable cause = failure; cause != null; cause = cause.getCause() == cause ? null : cause.getCause()) {
			if (cause instanceof ProviderException already) {
				return already;
			}
			if (cause instanceof ApiException api) {
				return new ProviderException(provider, geminiKind(api), null, failure); // the Gemini SDK exposes no headers
			}
			if (cause instanceof SocketTimeoutException || cause instanceof HttpTimeoutException
					|| cause instanceof InterruptedIOException || cause instanceof TimeoutException) {
				return new ProviderException(provider, Kind.TIMEOUT, null, failure);
			}
			if (cause instanceof IOException) {
				return new ProviderException(provider, Kind.UNAVAILABLE, null, failure);
			}
		}
		return new ProviderException(provider, Kind.OTHER, null, failure);
	}

	/**
	 * Gemini answers a key it does not know with 400 {@code INVALID_ARGUMENT} ("API key not valid"), not 401. The SDK's
	 * message is read here only to tell that 400 apart from other 400s; it never leaves this method.
	 */
	private static Kind geminiKind(ApiException api) {
		if (api.code() == 400) {
			String message = api.message() == null ? "" : api.message().toLowerCase(Locale.ROOT);
			if (message.contains("api key") || message.contains("api_key")) {
				return Kind.AUTH;
			}
		}
		return kindOf(api.code(), null);
	}

	/** The kind of a non-2xx status; {@code errorCode} is what {@link #errorCode} read from the body, or null. */
	static Kind kindOf(int status, String errorCode) {
		if (status == 401 || status == 403) {
			return Kind.AUTH;
		}
		if (status == 402) {
			return Kind.QUOTA;
		}
		if (status == 429) {
			return errorCode != null && QUOTA_CODES.contains(errorCode) ? Kind.QUOTA : Kind.RATE_LIMITED;
		}
		if (status == 404) {
			return Kind.NOT_FOUND;
		}
		if (status == 408) {
			return Kind.TIMEOUT;
		}
		if (status >= 500) {
			return Kind.UNAVAILABLE;
		}
		return Kind.OTHER;
	}

	/**
	 * The most specific error code of an error body, lower case, if it is one of {@link #QUOTA_CODES}; null otherwise.
	 * Looks at {@code error.details.error_code}, {@code error.code} and {@code error.type} (and the same at the top level).
	 * Reads at most 16 KiB and keeps nothing.
	 */
	static String errorCode(InputStream body) {
		if (body == null) {
			return null;
		}
		try {
			byte[] bytes = body.readNBytes(MAX_ERROR_BYTES);
			JsonNode root = JSON.readTree(new String(bytes, StandardCharsets.UTF_8));
			JsonNode error = root.path("error").isObject() ? root.path("error") : root;
			for (JsonNode candidate : new JsonNode[] { error.path("details").path("error_code"), error.path("code"), error.path("type") }) {
				if (candidate.isString()) {
					String code = candidate.asString().toLowerCase(Locale.ROOT);
					if (QUOTA_CODES.contains(code)) {
						return code;
					}
				}
			}
			return null;
		}
		catch (IOException | RuntimeException ex) {
			return null; // not JSON, or unreadable: the status decides
		}
	}

	/** {@code Retry-After} in whole seconds, if the provider sent one (an HTTP date is not understood). */
	static Duration retryAfter(String header) {
		if (header == null) {
			return null;
		}
		try {
			long seconds = (long) Math.ceil(Double.parseDouble(header.trim()));
			return seconds > 0 ? Duration.ofSeconds(seconds) : null;
		}
		catch (NumberFormatException ex) {
			return null;
		}
	}
}
