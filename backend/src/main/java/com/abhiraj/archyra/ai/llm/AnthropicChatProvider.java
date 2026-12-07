package com.abhiraj.archyra.ai.llm;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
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
 * Anthropic's Messages API ({@code POST /v1/messages}) for one request with the user's key: {@code x-api-key} and the
 * configured {@code anthropic-version} header, the rules in {@code system}, the turns in {@code messages},
 * {@code max_tokens} set, and the answer taken from the {@code text} content blocks only ({@code thinking} blocks are
 * never read). No {@code temperature}: the current API version refuses sampling parameters. Errors are classified like
 * the other adapters: 401/403 a refused key, 402 ({@code billing_error}) or a 429 carrying the spend-cap code an
 * exhausted account, other 429s a rate limit with its {@code retry-after}, 5xx and 529 ({@code overloaded_error})
 * unavailable. A refusal ({@code stop_reason: refusal}) or an empty answer is an empty answer.
 */
final class AnthropicChatProvider implements ChatProvider {

	private static final int MAX_RESPONSE_BYTES = 2 * 1024 * 1024;
	private static final Set<String> RESERVED = Set.of("model", "messages", "system", "max_tokens", "stream");
	private static final JsonMapper JSON = JsonMapper.builder().build();

	private final ProviderSettings settings;
	private final ApiKey key;
	private final String model;
	private final RestClient client;

	AnthropicChatProvider(ProviderSettings settings, ApiKey key, String model, RestClient client) {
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
		try {
			return client.post().uri(settings.base() + "/v1/messages").headers(this::headers).body(body(request)).exchange((req, res) -> {
				int status = res.getStatusCode().value();
				if (status < 200 || status >= 300) {
					throw OpenAiCompatibleChatProvider.failure(settings.id(), status, res.getHeaders(), res.getBody());
				}
				return answer(res.getBody().readNBytes(MAX_RESPONSE_BYTES));
			});
		}
		catch (ProviderException ex) {
			throw ex;
		}
		catch (RuntimeException ex) {
			throw ProviderErrors.classify(settings.id(), ex);
		}
	}

	/** The headers of every Anthropic call (also the key check's model list). */
	static void headers(HttpHeaders headers, ProviderSettings settings, ApiKey key) {
		headers.setContentType(MediaType.APPLICATION_JSON);
		headers.setAccept(List.of(MediaType.APPLICATION_JSON));
		headers.set("x-api-key", key.reveal().strip());
		headers.set("anthropic-version", settings.apiVersion());
	}

	private void headers(HttpHeaders headers) {
		headers(headers, settings, key);
	}

	private String body(LlmRequest request) {
		List<Map<String, String>> messages = new ArrayList<>();
		for (ChatTurn turn : request.history()) {
			messages.add(Map.of("role", turn.role() == ChatTurn.Role.USER ? "user" : "assistant", "content", turn.content()));
		}
		messages.add(Map.of("role", "user", "content", request.userMessage()));
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("model", model);
		body.put("max_tokens", settings.maxOutputTokens());
		body.put("system", request.system());
		body.put("messages", messages);
		settings.extraBody().forEach((name, value) -> {
			if (!RESERVED.contains(name)) {
				body.put(name, value);
			}
		});
		return JSON.writeValueAsString(body);
	}

	private LlmAnswer answer(byte[] bytes) throws IOException {
		JsonNode root;
		try {
			root = JSON.readTree(new String(bytes, StandardCharsets.UTF_8));
		}
		catch (RuntimeException ex) {
			throw new ProviderException(settings.id(), Kind.OTHER, null, null);
		}
		if ("refusal".equals(root.path("stop_reason").asString(""))) {
			throw new ProviderException(settings.id(), Kind.EMPTY, null, null);
		}
		StringBuilder text = new StringBuilder();
		for (JsonNode block : root.path("content")) {
			if ("text".equals(block.path("type").asString("")) && block.path("text").isString()) {
				text.append(block.path("text").asString());
			}
		}
		String cleaned = AnswerText.clean(text.toString());
		if (cleaned.isEmpty()) {
			throw new ProviderException(settings.id(), Kind.EMPTY, null, null);
		}
		return new LlmAnswer(cleaned, settings.id());
	}
}
