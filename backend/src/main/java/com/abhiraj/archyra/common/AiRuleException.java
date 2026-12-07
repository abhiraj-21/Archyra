package com.abhiraj.archyra.common;

import org.springframework.http.HttpStatus;

/**
 * An Ask AI request the rules refuse. Carries its own error code and status; the message is fixed text and never
 * echoes user input, a provider's response or a key.
 */
public class AiRuleException extends RuntimeException {

	private final String code;
	private final HttpStatus status;
	private final Long retryAfterSeconds;

	private AiRuleException(String code, HttpStatus status, String message) {
		this(code, status, message, null);
	}

	private AiRuleException(String code, HttpStatus status, String message, Long retryAfterSeconds) {
		super(message);
		this.code = code;
		this.status = status;
		this.retryAfterSeconds = retryAfterSeconds;
	}

	/** 409: the index of the analysis is not READY (the client reads {@code GET ai-index} for the state). */
	public static AiRuleException notReady() {
		return new AiRuleException("AI_NOT_READY", HttpStatus.CONFLICT,
				"Ask AI is not ready for this analysis yet. Check its index status.");
	}

	/** 409: an index that cannot be built again from what is stored. */
	public static AiRuleException reanalyzeRequired() {
		return new AiRuleException("AI_REANALYZE_REQUIRED", HttpStatus.CONFLICT,
				"Re-analyze this repository to enable Ask AI.");
	}

	/** 404: not yours, belongs to another analysis, deleted, or malformed in the URL. */
	public static AiRuleException conversationNotFound() {
		return new AiRuleException("CONVERSATION_NOT_FOUND", HttpStatus.NOT_FOUND, "Conversation not found");
	}

	/** 409: {@code archyra.ai.limits.messages-per-conversation} reached. */
	public static AiRuleException conversationFull() {
		return new AiRuleException("CONVERSATION_FULL", HttpStatus.CONFLICT,
				"This conversation is full. Start a new conversation to keep asking.");
	}

	/** 409: a question of this conversation is still being answered. */
	public static AiRuleException conversationBusy() {
		return new AiRuleException("CONVERSATION_BUSY", HttpStatus.CONFLICT,
				"A question in this conversation is still being answered. Wait for it to finish.");
	}

	/** 409: {@code archyra.ai.limits.conversations-per-analysis} reached. */
	public static AiRuleException tooManyConversations() {
		return new AiRuleException("TOO_MANY_CONVERSATIONS", HttpStatus.CONFLICT,
				"This repository has too many conversations. Delete one to start another.");
	}

	// ---- bring your own key -----------------------------------------------------------------

	/** 409: the user has no API key saved, so chat is locked. Nothing was sent anywhere. */
	public static AiRuleException keyRequired() {
		return new AiRuleException("AI_KEY_REQUIRED", HttpStatus.CONFLICT,
				"Ask AI needs your own AI provider API key. Add one on the Ask AI tab or in Settings.");
	}

	/** 409: the saved key was refused by its provider (401/403) and is marked INVALID. */
	public static AiRuleException keyRejected() {
		return new AiRuleException("AI_KEY_REJECTED", HttpStatus.CONFLICT, "Your API key was rejected. Update it in Settings.");
	}

	/** 400: the provider refused the pasted key; nothing was saved. */
	public static AiRuleException invalidApiKey() {
		return new AiRuleException("INVALID_API_KEY", HttpStatus.BAD_REQUEST, "The provider rejected this API key. Nothing was saved.");
	}

	/** 400: the key works but the provider refused the model that was typed; nothing was saved. */
	public static AiRuleException invalidModel() {
		return new AiRuleException("INVALID_MODEL", HttpStatus.BAD_REQUEST,
				"The provider did not accept that model. Nothing was saved; check the model id or leave it empty.");
	}

	/** 502: the key could not be checked (network, timeout, 5xx); nothing was changed. */
	public static AiRuleException providerUnreachable() {
		return new AiRuleException("PROVIDER_UNREACHABLE", HttpStatus.BAD_GATEWAY,
				"Could not reach the provider to check the key. Nothing was changed; try again in a moment.");
	}

	/** 429: the user's provider rate-limited the question; {@code Retry-After} is the provider's when it sent one. */
	public static AiRuleException providerRateLimited(Long retryAfterSeconds) {
		return new AiRuleException("PROVIDER_RATE_LIMITED", HttpStatus.TOO_MANY_REQUESTS,
				"Your AI provider is rate limiting your key. Wait a moment and ask again.", retryAfterSeconds);
	}

	/** 402: the account behind the user's key has no credit or quota left. */
	public static AiRuleException providerQuotaExhausted() {
		return new AiRuleException("PROVIDER_QUOTA_EXHAUSTED", HttpStatus.PAYMENT_REQUIRED,
				"Your AI provider account has no credit or quota left. Add credit with your provider or use another key.");
	}

	/** 502: the user's provider could not answer (5xx, timeout, an empty answer, a model it does not know). */
	public static AiRuleException providerUnavailable() {
		return new AiRuleException("PROVIDER_UNAVAILABLE", HttpStatus.BAD_GATEWAY,
				"Your AI provider could not answer right now. Try again in a moment; if you set a custom model, check it in Settings.");
	}

	/**
	 * 422: nothing in this repository relates to the question, so it was never sent to a provider, not counted and not stored.
	 * The text is fixed (it never echoes the question).
	 */
	public static AiRuleException questionNotAnswerable() {
		return new AiRuleException("QUESTION_NOT_ANSWERABLE", HttpStatus.UNPROCESSABLE_ENTITY,
				"I couldn't find anything in this repository that relates to that question, so nothing was sent to the AI and it wasn't counted. "
						+ "Try asking about a class, a file, or how something works.");
	}

	public String code() {
		return code;
	}

	public HttpStatus status() {
		return status;
	}

	/** Seconds for a {@code Retry-After} header, or null for none. */
	public Long retryAfterSeconds() {
		return retryAfterSeconds;
	}
}
