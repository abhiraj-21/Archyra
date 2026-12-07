package com.abhiraj.archyra.ai.llm;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

import com.abhiraj.archyra.ai.llm.ProviderException.Kind;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Any provider that speaks the OpenAI chat-completions protocol (OpenAI itself, Groq, OpenRouter, Z AI, Cohere, NVIDIA NIM,
 * LLM7, Kilo, Gonka), driven only by its {@link ProviderSettings} and built for one request with the user's key. Plain
 * {@code RestClient} on purpose: exact control of the headers (the key goes only into this provider's
 * {@code Authorization}), of the errors (status, {@code Retry-After} and a quota error code; a body never reaches a
 * message) and of the answer (only {@code message.content} is read; {@code reasoning_content} and friends never are).
 * One attempt, no retries.
 */
final class OpenAiCompatibleChatProvider implements ChatProvider {

	private static final double TEMPERATURE = 0.2;
	private static final int MAX_RESPONSE_BYTES = 2 * 1024 * 1024;
	private static final Set<String> RESERVED = Set.of("model", "messages", "stream");
	private static final JsonMapper JSON = JsonMapper.builder().build();

	private final ProviderSettings settings;
	private final ApiKey key;
	private final String model;
	private final RestClient client;

	OpenAiCompatibleChatProvider(ProviderSettings settings, ApiKey key, String model, RestClient client) {
		this.settings = settings;
		this.key = key;
		this.model = model;
		this.client = client;
	}

	@Override
	public String id() {
		return settings.id();
	}

	@Override
	public String displayName() {
		return settings.displayName();
	}

	@Override
	public int contextBudgetTokens() {
		return settings.maxContextTokens();
	}

	@Override
	public LlmAnswer chat(LlmRequest request) {
		return post(body(request, settings.maxOutputTokens()), true);
	}

	/** A one-line completion that proves the key works (for providers whose model list needs no key). */
	void ping() {
		post(body(new LlmRequest("Reply with OK.", List.of(), "OK?"), 16), false);
	}

	private LlmAnswer post(String body, boolean needText) {
		try {
			return client.post().uri(settings.base() + "/chat/completions").headers(this::headers).body(body).exchange((req, res) -> {
				int status = res.getStatusCode().value();
				if (status < 200 || status >= 300) {
					throw failure(settings.id(), status, res.getHeaders(), res.getBody());
				}
				byte[] bytes = res.getBody().readNBytes(MAX_RESPONSE_BYTES);
				return needText ? answer(bytes) : new LlmAnswer("", settings.id());
			});
		}
		catch (ProviderException ex) {
			throw ex;
		}
		catch (RuntimeException ex) {
			throw ProviderErrors.classify(settings.id(), ex);
		}
	}

	/** The exception for a non-2xx response: status, {@code Retry-After} of a 429, and a quota code read from the body. */
	static ProviderException failure(String provider, int status, HttpHeaders headers, java.io.InputStream body) {
		String code = status == 429 || status == 402 || status == 400 ? ProviderErrors.errorCode(body) : null;
		Kind kind = ProviderErrors.kindOf(status, code);
		Duration retryAfter = kind == Kind.RATE_LIMITED ? ProviderErrors.retryAfter(headers.getFirst(HttpHeaders.RETRY_AFTER)) : null;
		return new ProviderException(provider, kind, retryAfter, null);
	}

	private void headers(HttpHeaders headers) {
		headers.setContentType(MediaType.APPLICATION_JSON);
		headers.setAccept(List.of(MediaType.APPLICATION_JSON));
		headers.setBearerAuth(key.reveal().strip());
	}

	private String body(LlmRequest request, int maxTokens) {
		List<Map<String, String>> messages = new ArrayList<>();
		messages.add(Map.of("role", "system", "content", request.system()));
		for (ChatTurn turn : request.history()) {
			messages.add(Map.of("role", turn.role() == ChatTurn.Role.USER ? "user" : "assistant", "content", turn.content()));
		}
		messages.add(Map.of("role", "user", "content", request.userMessage()));
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("model", model);
		body.put("messages", messages);
		if (settings.sendTemperature()) {
			body.put("temperature", TEMPERATURE);
		}
		body.put(settings.maxTokensField(), maxTokens);
		body.put("stream", false);
		if (settings.reasoningEffort() != null && !settings.reasoningEffort().isBlank()) {
			body.put("reasoning_effort", settings.reasoningEffort().strip());
		}
		settings.extraBody().forEach((name, value) -> {
			if (!RESERVED.contains(name)) {
				body.put(name, value);
			}
		});
		return JSON.writeValueAsString(body);
	}

	/** The cleaned text of a 2xx body, or the failure it describes. */
	private LlmAnswer answer(byte[] bytes) throws IOException {
		JsonNode root;
		try {
			root = JSON.readTree(new String(bytes, StandardCharsets.UTF_8));
		}
		catch (RuntimeException ex) {
			throw new ProviderException(settings.id(), Kind.OTHER, null, null); // not JSON; nothing of it is kept
		}
		JsonNode choice = root.path("choices").path(0);
		if (choice.isMissingNode()) {
			// some providers (OpenRouter) report a failure inside a 200: classify it like the status it carries
			JsonNode error = root.path("error");
			if (!error.isMissingNode()) {
				int code = error.path("code").asInt(0);
				throw new ProviderException(settings.id(), code == 0 ? Kind.UNAVAILABLE : ProviderErrors.kindOf(code, null), null, null);
			}
			throw new ProviderException(settings.id(), Kind.EMPTY, null, null);
		}
		if ("content_filter".equals(choice.path("finish_reason").asString(""))) {
			throw new ProviderException(settings.id(), Kind.EMPTY, null, null);
		}
		String text = AnswerText.clean(content(choice.path("message").path("content")));
		if (text.isEmpty()) {
			throw new ProviderException(settings.id(), Kind.EMPTY, null, null);
		}
		return new LlmAnswer(text, settings.id());
	}

	/** {@code content} is a string, or a list of parts with a {@code text} (some providers). */
	private static String content(JsonNode content) {
		if (content.isString()) {
			return content.asString();
		}
		if (content.isArray()) {
			StringBuilder text = new StringBuilder();
			for (JsonNode part : content) {
				if (part.path("text").isString()) {
					text.append(part.path("text").asString());
				}
			}
			return text.toString();
		}
		return "";
	}
}
