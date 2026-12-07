package com.abhiraj.archyra.ai.llm;

import java.util.Objects;

import com.fasterxml.jackson.annotation.JsonValue;

/**
 * A user's provider API key in clear text, for the length of one request. It exists only so the key cannot leak by
 * accident: {@code toString} and JSON say {@code [redacted]}, equality is identity (so it is useless as a map or cache key),
 * and the text is reachable only through {@link #reveal()}, which only the provider adapters call, to put it in an
 * outgoing header. Never log, store, return or wrap it; the encrypted form lives in {@code ai_user_keys}.
 */
public final class ApiKey {

	private static final String REDACTED = "[redacted]";

	private final String value;

	private ApiKey(String value) {
		this.value = value;
	}

	/** @throws IllegalArgumentException for a null or blank value (the message never contains the value) */
	public static ApiKey of(String value) {
		if (value == null || value.isBlank()) {
			throw new IllegalArgumentException("An API key cannot be empty");
		}
		return new ApiKey(value);
	}

	/** The key itself, for an outgoing request header. Nothing else may call this. */
	public String reveal() {
		return value;
	}

	/** The last four characters, the only part of a key the API ever shows. */
	public String last4() {
		return value.length() <= 4 ? value : value.substring(value.length() - 4);
	}

	@Override
	@JsonValue
	public String toString() {
		return REDACTED;
	}

	@Override
	public boolean equals(Object other) {
		return this == other;
	}

	@Override
	public int hashCode() {
		return Objects.hashCode(System.identityHashCode(this));
	}
}
