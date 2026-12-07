package com.abhiraj.archyra.ai.llm;

import java.time.Duration;

/**
 * A provider call that did not give an answer. With "bring your own key" nothing is retried on another provider: the kind
 * decides what the user is told. The message is fixed text: it never carries a provider's response body, the prompt or a
 * key, and the cause (which can carry a body) is never logged or returned.
 */
public class ProviderException extends RuntimeException {

	public enum Kind {
		/** 401 or 403: the user's key was refused. The key is marked INVALID. */
		AUTH,
		/** 429 that is a rate limit. Carries the provider's {@code Retry-After} when it sent one. */
		RATE_LIMITED,
		/** 402, or a 429 whose error code says the account is out of credit or quota. */
		QUOTA,
		/** 5xx, 529 or no connection. */
		UNAVAILABLE,
		TIMEOUT,
		/** 404: the model (or the endpoint) does not exist, usually a model the user typed. */
		NOT_FOUND,
		/** No text came back (blocked, or the whole output went into thinking). */
		EMPTY,
		/** Anything else, for example a 400. */
		OTHER
	}

	private final String provider;
	private final Kind kind;
	private final Duration retryAfter;

	public ProviderException(String provider, Kind kind, Duration retryAfter, Throwable cause) {
		super(provider + " " + kind, cause);
		this.provider = provider;
		this.kind = kind;
		this.retryAfter = retryAfter;
	}

	/** The id of the provider, as configured. */
	public String provider() {
		return provider;
	}

	public Kind kind() {
		return kind;
	}

	/** How long the provider asked to be left alone (a 429's {@code Retry-After}); null when it did not say. */
	public Duration retryAfter() {
		return retryAfter;
	}
}
