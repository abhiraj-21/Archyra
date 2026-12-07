package com.abhiraj.archyra.ai;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.anyRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.WireMock;
import com.github.tomakehurst.wiremock.extension.ResponseDefinitionTransformerV2;
import com.github.tomakehurst.wiremock.http.Request;
import com.github.tomakehurst.wiremock.http.ResponseDefinition;
import com.github.tomakehurst.wiremock.stubbing.ServeEvent;
import com.github.tomakehurst.wiremock.verification.LoggedRequest;

import tools.jackson.databind.json.JsonMapper;

/**
 * WireMock as the fake provider HTTP servers, speaking the real wire formats: Gemini's {@code generateContent}, the
 * OpenAI-compatible {@code chat/completions} and Anthropic's {@code /v1/messages}. A {@code GET} (the key check's model list,
 * OpenRouter's {@code /key}) answers 200. The fake model computes its answer from the request it receives (the prompt), so a
 * test can cite the number a context item really got.
 *
 * <p>Keys: every request's key is read from the header its protocol uses ({@code Authorization: Bearer},
 * {@code x-goog-api-key}, {@code x-api-key}); {@link Server#rejectKey} makes a key fail like the real provider refuses it
 * (Gemini: 400 {@code INVALID_ARGUMENT} "API key not valid"; the others: 401), and {@link Server#keys} lists the keys that
 * arrived, so a test can prove which user's key reached which provider.
 */
public final class FakeProviders {

	private static final JsonMapper JSON = JsonMapper.builder().build();
	private static final Pattern ITEM = Pattern.compile("\\[(\\d+)\\] (?:CLASS|INTERFACE|METHOD|FUNCTION) (\\S+) ");

	/** What every failure body says; it must never reach a client or a log. */
	public static final String ERROR_BODY_MARKER = "PROVIDER-ERROR-BODY";

	public enum Shape {
		GEMINI, OPENAI, ANTHROPIC
	}

	/** One fake provider. */
	public static final class Server {

		private final Shape shape;
		private final WireMockServer wireMock;
		private final Set<String> rejected = ConcurrentHashMap.newKeySet();
		private volatile Function<String, String> answer = prompt -> "default answer";
		private volatile Runnable beforeAnswer = () -> {
		};
		private volatile String rawBody;

		Server(Shape shape) {
			this.shape = shape;
			this.wireMock = new WireMockServer(wireMockConfig().dynamicPort().extensions(new Transformer(this)));
			wireMock.start();
			reset();
		}

		public String baseUrl() {
			return wireMock.baseUrl();
		}

		/** Back to "accepts every key and answers with the default text": no failure stubs, a cleared journal. */
		public void reset() {
			wireMock.resetAll();
			rejected.clear();
			answer = prompt -> "default answer";
			beforeAnswer = () -> {
			};
			rawBody = null;
			wireMock.stubFor(WireMock.any(urlPathMatching(".*")).willReturn(aResponse().withTransformers("fake-model")));
		}

		/** The answer is computed from the raw request body (the prompt, JSON-escaped). */
		public void answerWith(Function<String, String> answer) {
			this.answer = answer;
		}

		public void answerWith(String text) {
			this.answer = prompt -> text;
		}

		/** The next answers are exactly this JSON body with a 200 (to test shapes the normal answer never has). */
		public void answerWithRawBody(String json) {
			this.rawBody = json;
		}

		/** This key is refused from now on, as the real provider refuses a wrong or revoked key. */
		public void rejectKey(String key) {
			rejected.add(key);
		}

		/**
		 * Every request announces itself on {@code entered}, then waits for {@code release} before it is answered: a call that
		 * is deterministically "in flight", without sleeps.
		 */
		public void holdRequests(CountDownLatch entered, CountDownLatch release) {
			this.beforeAnswer = () -> {
				entered.countDown();
				try {
					release.await();
				}
				catch (InterruptedException ex) {
					Thread.currentThread().interrupt();
				}
			};
		}

		/** Every chat call (POST) now gets this status, with a body that must never reach a client. Key checks (GET) still work. */
		public void failWith(int status) {
			failWithBody(status, "{\"error\":{\"message\":\"" + ERROR_BODY_MARKER + "\",\"code\":" + status + "}}");
		}

		/** Every chat call (POST) gets this status and body. */
		public void failWithBody(int status, String body) {
			wireMock.stubFor(WireMock.post(urlPathMatching(".*")).atPriority(1)
					.willReturn(aResponse().withStatus(status).withHeader("Content-Type", "application/json").withBody(body)));
		}

		/** Every request, key checks included, gets this status: the provider is down. */
		public void failEverythingWith(int status) {
			wireMock.stubFor(WireMock.any(urlPathMatching(".*")).atPriority(1)
					.willReturn(aResponse().withStatus(status).withHeader("Content-Type", "application/json")
							.withBody("{\"error\":{\"message\":\"" + ERROR_BODY_MARKER + "\"}}")));
		}

		/** A 429 with a {@code Retry-After} on every chat call. */
		public void rateLimitedFor(int seconds) {
			wireMock.stubFor(WireMock.post(urlPathMatching(".*")).atPriority(1)
					.willReturn(aResponse().withStatus(429).withHeader("Retry-After", String.valueOf(seconds))
							.withHeader("Content-Type", "application/json")
							.withBody("{\"error\":{\"message\":\"" + ERROR_BODY_MARKER + "\",\"code\":429}}")));
		}

		/** Every chat call waits this long before it is answered. */
		public void delayBy(int millis) {
			wireMock.stubFor(WireMock.post(urlPathMatching(".*")).atPriority(1)
					.willReturn(aResponse().withFixedDelay(millis).withTransformers("fake-model")));
		}

		/** Chat calls (POST). */
		public int requestCount() {
			return wireMock.findAll(postRequestedFor(urlPathMatching(".*"))).size();
		}

		/** Key checks (GET). */
		public int checkCount() {
			return wireMock.findAll(getRequestedFor(urlPathMatching(".*"))).size();
		}

		/** Chat calls (POST). */
		public List<LoggedRequest> requests() {
			return wireMock.findAll(postRequestedFor(urlPathMatching(".*")));
		}

		/** Every request, GET and POST. */
		public List<LoggedRequest> allRequests() {
			return wireMock.findAll(anyRequestedFor(urlPathMatching(".*")));
		}

		public LoggedRequest lastRequest() {
			return requests().getLast();
		}

		/** The key of every request that arrived (checks and chat calls), in order. */
		public List<String> keys() {
			return allRequests().stream().map(FakeProviders::keyOf).toList();
		}

		String answerFor(String requestBody) {
			beforeAnswer.run();
			return answer.apply(requestBody);
		}

		String rawBody() {
			return rawBody;
		}

		boolean rejects(Request request) {
			String key = keyOf(request);
			return key != null && rejected.contains(key);
		}

		ResponseDefinition refusal() {
			if (shape == Shape.GEMINI) {
				return new com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder().withStatus(400)
						.withHeader("Content-Type", "application/json")
						.withBody("{\"error\":{\"code\":400,\"message\":\"API key not valid. Please pass a valid API key. " + ERROR_BODY_MARKER
								+ "\",\"status\":\"INVALID_ARGUMENT\"}}").build();
			}
			return new com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder().withStatus(401)
					.withHeader("Content-Type", "application/json")
					.withBody("{\"error\":{\"message\":\"" + ERROR_BODY_MARKER + "\",\"type\":\"authentication_error\"}}").build();
		}

		String json(String text) {
			return switch (shape) {
				case GEMINI -> JSON.writeValueAsString(Map.of(
						"candidates", List.of(Map.of("index", 0, "finishReason", "STOP",
								"content", Map.of("role", "model", "parts", List.of(Map.of("text", text))))),
						"usageMetadata", Map.of("promptTokenCount", 10, "candidatesTokenCount", 5, "totalTokenCount", 15),
						"modelVersion", "fake"));
				case ANTHROPIC -> JSON.writeValueAsString(Map.of(
						"id", "msg_fake", "type", "message", "role", "assistant", "model", "fake",
						"content", List.of(Map.of("type", "thinking", "thinking", "PRIVATE-THOUGHTS"), Map.of("type", "text", "text", text)),
						"stop_reason", "end_turn", "usage", Map.of("input_tokens", 10, "output_tokens", 5)));
				case OPENAI -> JSON.writeValueAsString(Map.of(
						"id", "chatcmpl-fake", "object", "chat.completion", "created", 1700000000L, "model", "fake",
						"choices", List.of(Map.of("index", 0, "finish_reason", "stop",
								"message", Map.of("role", "assistant", "content", text))),
						"usage", Map.of("prompt_tokens", 10, "completion_tokens", 5, "total_tokens", 15)));
			};
		}

		String list() {
			return shape == Shape.GEMINI ? "{\"models\":[]}" : "{\"data\":[]}";
		}
	}

	private static final class Transformer implements ResponseDefinitionTransformerV2 {

		private final Server server;

		Transformer(Server server) {
			this.server = server;
		}

		@Override
		public ResponseDefinition transform(ServeEvent event) {
			Request request = event.getRequest();
			if (server.rejects(request)) {
				return server.refusal();
			}
			Integer delay = event.getResponseDefinition().getFixedDelayMilliseconds(); // a transformed response keeps its delay
			if ("GET".equals(request.getMethod().getName())) {
				return new com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder().withStatus(200)
						.withHeader("Content-Type", "application/json").withBody(server.list()).build();
			}
			String text = server.answerFor(request.getBodyAsString());
			String raw = server.rawBody();
			return new com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder().withStatus(200).withFixedDelay(delay)
					.withHeader("Content-Type", "application/json").withBody(raw != null ? raw : server.json(text)).build();
		}

		@Override
		public boolean applyGlobally() {
			return false;
		}

		@Override
		public String getName() {
			return "fake-model";
		}
	}

	public static final Server GEMINI = new Server(Shape.GEMINI);
	public static final Server GROQ = new Server(Shape.OPENAI);
	public static final Server OPENAI = new Server(Shape.OPENAI);
	public static final Server ANTHROPIC = new Server(Shape.ANTHROPIC);
	public static final Server OPENROUTER = new Server(Shape.OPENAI);
	public static final Server ZAI = new Server(Shape.OPENAI);
	public static final Server COHERE = new Server(Shape.OPENAI);
	public static final Server NVIDIA = new Server(Shape.OPENAI);
	public static final Server LLM7 = new Server(Shape.OPENAI);
	public static final Server KILO = new Server(Shape.OPENAI);
	public static final Server GONKA = new Server(Shape.OPENAI);

	/** Provider id → fake server, for the base URLs of the test configuration. */
	public static final Map<String, Server> BY_PROVIDER = Map.ofEntries(Map.entry("gemini", GEMINI), Map.entry("groq", GROQ),
			Map.entry("openai", OPENAI), Map.entry("anthropic", ANTHROPIC), Map.entry("openrouter", OPENROUTER), Map.entry("zai", ZAI),
			Map.entry("cohere", COHERE), Map.entry("nvidia-nim", NVIDIA), Map.entry("llm7", LLM7), Map.entry("kilo", KILO),
			Map.entry("gonka", GONKA));

	private FakeProviders() {
	}

	/** Every fake server back to "accepts every key and answers with the default text". */
	public static void resetAll() {
		BY_PROVIDER.values().forEach(Server::reset);
	}

	/** Chat calls over every fake server. */
	public static int totalRequests() {
		return BY_PROVIDER.values().stream().mapToInt(Server::requestCount).sum();
	}

	/** The key a request carried, from the header its protocol uses; null when none. */
	static String keyOf(Request request) {
		String bearer = request.getHeader("Authorization");
		if (bearer != null && bearer.startsWith("Bearer ")) {
			return bearer.substring("Bearer ".length());
		}
		if (request.containsHeader("x-goog-api-key")) {
			return request.getHeader("x-goog-api-key");
		}
		if (request.containsHeader("x-api-key")) {
			return request.getHeader("x-api-key");
		}
		return null;
	}

	/** The number a context item got in a prompt: the {@code n} of {@code [n] METHOD <qualified name that contains the fragment>}. */
	public static int itemNumber(String requestBody, String qualifiedNameFragment) {
		Matcher matcher = ITEM.matcher(unescape(requestBody));
		while (matcher.find()) {
			if (matcher.group(2).contains(qualifiedNameFragment)) {
				return Integer.parseInt(matcher.group(1));
			}
		}
		throw new AssertionError("No context item for " + qualifiedNameFragment + " in the prompt");
	}

	/** How many numbered context items the prompt holds. */
	public static int itemCount(String requestBody) {
		Matcher matcher = Pattern.compile("(?m)^\\[(\\d+)\\] ").matcher(unescape(requestBody));
		int count = 0;
		while (matcher.find()) {
			count++;
		}
		return count;
	}

	/** The request body as the model reads it: JSON string escapes undone. */
	public static String unescape(String body) {
		return body.replace("\\n", "\n").replace("\\\"", "\"").replace("\\\\", "\\");
	}
}
