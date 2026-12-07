package com.abhiraj.archyra.ai.llm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

import com.abhiraj.archyra.ai.AiProperties;
import com.abhiraj.archyra.ai.FakeProviders;
import com.abhiraj.archyra.ai.llm.ProviderException.Kind;
import com.abhiraj.archyra.ai.llm.ProviderSettings.Protocol;
import com.abhiraj.archyra.ai.llm.ProviderSettings.Validation;
import com.github.tomakehurst.wiremock.verification.LoggedRequest;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The three protocol adapters and the key check on the wire, against the WireMock fakes (no Spring): the right auth header
 * for each protocol and nothing else, the request shape the configuration asks for, the answer read only from the text, and
 * every failure classified by status (and a quota code) without a body or a key in any message.
 */
class ProviderWireTest {

	private static final String KEY = "sk-wire-test-key-123456";
	private static final JsonMapper JSON = JsonMapper.builder().build();
	private static final LlmRequest REQUEST = new LlmRequest("RULES", List.of(new ChatTurn(ChatTurn.Role.USER, "EARLIER"),
			new ChatTurn(ChatTurn.Role.ASSISTANT, "EARLIER-ANSWER")), "QUESTION");

	private final AiProperties properties = properties(Map.of());
	private final ProviderClients clients = new ProviderClients(properties);

	@BeforeEach
	void reset() {
		FakeProviders.resetAll();
	}

	private static AiProperties properties(Map<String, String> extra) {
		Map<String, String> values = new HashMap<>(Map.of("archyra.ai.embedding.model-uri", "file:unused", "archyra.ai.embedding.tokenizer-uri",
				"file:unused", "archyra.ai.timeout.connect", "1s", "archyra.ai.timeout.read", "2s", "archyra.ai.timeout.total", "3s"));
		values.putAll(extra);
		return new Binder(new MapConfigurationPropertySource(values)).bind("archyra.ai", AiProperties.class).get();
	}

	private static ProviderSettings settings(String id, Protocol protocol, FakeProviders.Server server, String tokensField, boolean temperature,
			String reasoning, Map<String, Object> extra, Validation validation, String validationPath) {
		return new ProviderSettings(id, id.toUpperCase(), protocol, server.baseUrl() + (protocol == Protocol.OPENAI ? "/v1" : ""), "default-model",
				4000, 900, tokensField, temperature, reasoning, extra, validation, validationPath, protocol == Protocol.ANTHROPIC ? "2026-10-21" : null,
				"https://example.invalid/keys", null);
	}

	private static ProviderSettings openAi() {
		return settings("openai", Protocol.OPENAI, FakeProviders.OPENAI, "max_completion_tokens", false, "none", Map.of(), Validation.MODELS, "/models");
	}

	private static ProviderSettings groq() {
		return settings("groq", Protocol.OPENAI, FakeProviders.GROQ, "max_tokens", true, null, Map.of(), Validation.MODELS, "/models");
	}

	private static ProviderSettings anthropic() {
		return settings("anthropic", Protocol.ANTHROPIC, FakeProviders.ANTHROPIC, "max_tokens", false, null,
				Map.of("output_config", Map.of("effort", "low")), Validation.MODELS, "/v1/models?limit=1");
	}

	private static ProviderSettings gemini() {
		return settings("gemini", Protocol.GEMINI, FakeProviders.GEMINI, "max_tokens", true, null, Map.of(), Validation.MODELS,
				"/v1beta/models?pageSize=1");
	}

	private static ProviderSettings cohere() {
		return settings("cohere", Protocol.OPENAI, FakeProviders.COHERE, "max_tokens", true, null, Map.of(), Validation.COMPLETION, "/models");
	}

	private LlmAnswer ask(ProviderSettings settings, String model) {
		return clients.forUser(settings, ApiKey.of(KEY), model).chat(REQUEST);
	}

	// ---- request shapes ------------------------------------------------------------------------

	@Test
	void openAiGetsABearerKeyMaxCompletionTokensNoTemperatureAndTheUsersModel() {
		FakeProviders.OPENAI.answerWith("an answer");

		LlmAnswer answer = ask(openAi(), "gpt-user-choice");

		assertThat(answer.text()).isEqualTo("an answer");
		assertThat(answer.provider()).isEqualTo("openai");
		LoggedRequest sent = FakeProviders.OPENAI.lastRequest();
		assertThat(sent.getUrl()).isEqualTo("/v1/chat/completions");
		assertThat(sent.getHeader("Authorization")).isEqualTo("Bearer " + KEY);
		assertThat(sent.containsHeader("x-api-key")).isFalse();
		String body = sent.getBodyAsString();
		assertThat(body).contains("\"model\":\"gpt-user-choice\"").contains("\"max_completion_tokens\":900").contains("\"reasoning_effort\":\"none\"")
				.doesNotContain("temperature").doesNotContain("\"max_tokens\"").doesNotContain(KEY);
		JsonNode messages = JSON.readTree(body).path("messages"); // field order inside a message is not fixed: read it as JSON
		assertThat(messages.path(0).path("role").asString()).isEqualTo("system");
		assertThat(messages.path(0).path("content").asString()).isEqualTo("RULES");
		assertThat(messages.path(2).path("content").asString()).isEqualTo("EARLIER-ANSWER");
		assertThat(messages.path(3).path("content").asString()).isEqualTo("QUESTION");
	}

	@Test
	void anOpenAiCompatibleProviderGetsMaxTokensAndATemperature() {
		ask(groq(), "default-model");

		String body = FakeProviders.GROQ.lastRequest().getBodyAsString();
		assertThat(body).contains("\"max_tokens\":900").contains("\"temperature\":0.2").doesNotContain("max_completion_tokens");
	}

	@Test
	void anthropicGetsXApiKeyAndTheVersionTheSystemPromptOnTopAndOnlyTheTextBlocksAreRead() {
		FakeProviders.ANTHROPIC.answerWith("the claude answer");

		LlmAnswer answer = ask(anthropic(), "claude-haiku-5-5");

		assertThat(answer.text()).isEqualTo("the claude answer").doesNotContain("PRIVATE-THOUGHTS"); // the thinking block is never read
		LoggedRequest sent = FakeProviders.ANTHROPIC.lastRequest();
		assertThat(sent.getUrl()).isEqualTo("/v1/messages");
		assertThat(sent.getHeader("x-api-key")).isEqualTo(KEY);
		assertThat(sent.getHeader("anthropic-version")).isEqualTo("2026-10-21");
		assertThat(sent.containsHeader("Authorization")).isFalse();
		String body = sent.getBodyAsString();
		JsonNode json = JSON.readTree(body);
		assertThat(json.path("system").asString()).isEqualTo("RULES");
		assertThat(json.path("max_tokens").asInt()).isEqualTo(900);
		assertThat(json.path("model").asString()).isEqualTo("claude-haiku-5-5");
		assertThat(json.path("output_config").path("effort").asString()).isEqualTo("low");
		assertThat(body).doesNotContain("temperature");
		for (JsonNode message : json.path("messages")) {
			assertThat(message.path("role").asString()).isIn("user", "assistant"); // the rules are never a message
		}
	}

	@Test
	void geminiGetsTheKeyInXGoogApiKey() {
		FakeProviders.GEMINI.answerWith("from gemini");

		assertThat(ask(gemini(), "gemini-model").text()).isEqualTo("from gemini");

		LoggedRequest sent = FakeProviders.GEMINI.lastRequest();
		assertThat(sent.getHeader("x-goog-api-key")).isEqualTo(KEY);
		assertThat(sent.getUrl()).contains("gemini-model");
	}

	@Test
	void anAnthropicRefusalOrEmptyTextIsAnEmptyAnswer() {
		FakeProviders.ANTHROPIC.answerWithRawBody("{\"content\":[],\"stop_reason\":\"refusal\"}");
		assertThatThrownBy(() -> ask(anthropic(), "m")).isInstanceOfSatisfying(ProviderException.class, ex -> assertThat(ex.kind()).isEqualTo(Kind.EMPTY));
		FakeProviders.ANTHROPIC.answerWithRawBody("{\"content\":[{\"type\":\"thinking\",\"thinking\":\"x\"}],\"stop_reason\":\"end_turn\"}");
		assertThatThrownBy(() -> ask(anthropic(), "m")).isInstanceOfSatisfying(ProviderException.class, ex -> assertThat(ex.kind()).isEqualTo(Kind.EMPTY));
	}

	// ---- failures ------------------------------------------------------------------------------

	private ProviderException failure(ProviderSettings settings) {
		try {
			clients.forUser(settings, ApiKey.of(KEY), "m").chat(REQUEST);
		}
		catch (ProviderException ex) {
			assertThat(ex.getMessage()).doesNotContain(FakeProviders.ERROR_BODY_MARKER).doesNotContain(KEY);
			return ex;
		}
		throw new AssertionError("expected a failure");
	}

	@ParameterizedTest
	@ValueSource(ints = { 401, 403 })
	void aRefusedKeyIsAuth(int status) {
		FakeProviders.OPENAI.failWith(status);
		FakeProviders.ANTHROPIC.failWith(status);

		assertThat(failure(openAi()).kind()).isEqualTo(Kind.AUTH);
		assertThat(failure(anthropic()).kind()).isEqualTo(Kind.AUTH);
	}

	@Test
	void geminisInvalidArgumentForAnUnknownKeyIsAuthToo() {
		FakeProviders.GEMINI.rejectKey(KEY);

		assertThat(failure(gemini()).kind()).isEqualTo(Kind.AUTH);
	}

	@Test
	void aRateLimitKeepsTheProvidersRetryAfterWhenItSentOne() {
		FakeProviders.OPENAI.rateLimitedFor(7);
		ProviderException with = failure(openAi());
		assertThat(with.kind()).isEqualTo(Kind.RATE_LIMITED);
		assertThat(with.retryAfter()).isEqualTo(Duration.ofSeconds(7));

		FakeProviders.OPENAI.reset();
		FakeProviders.OPENAI.failWith(429);
		ProviderException without = failure(openAi());
		assertThat(without.kind()).isEqualTo(Kind.RATE_LIMITED);
		assertThat(without.retryAfter()).isNull();
	}

	@Test
	void anEmptyAccountIsQuotaWhetherItIs402OrA429WithAQuotaCode() {
		FakeProviders.OPENAI.failWith(402);
		assertThat(failure(openAi()).kind()).isEqualTo(Kind.QUOTA);

		FakeProviders.OPENAI.reset();
		FakeProviders.OPENAI.failWithBody(429, "{\"error\":{\"message\":\"" + FakeProviders.ERROR_BODY_MARKER + "\",\"type\":\"insufficient_quota\",\"code\":\"insufficient_quota\"}}");
		assertThat(failure(openAi()).kind()).isEqualTo(Kind.QUOTA);

		FakeProviders.ANTHROPIC.failWithBody(429, "{\"type\":\"error\",\"error\":{\"type\":\"rate_limit_error\",\"message\":\"" + FakeProviders.ERROR_BODY_MARKER
				+ "\",\"details\":{\"error_code\":\"enforced_spend_limit_reached\"}}}");
		assertThat(failure(anthropic()).kind()).isEqualTo(Kind.QUOTA);

		FakeProviders.ANTHROPIC.reset();
		FakeProviders.ANTHROPIC.failWithBody(402, "{\"type\":\"error\",\"error\":{\"type\":\"billing_error\",\"message\":\"" + FakeProviders.ERROR_BODY_MARKER + "\"}}");
		assertThat(failure(anthropic()).kind()).isEqualTo(Kind.QUOTA);
	}

	@ParameterizedTest
	@ValueSource(ints = { 500, 502, 503, 529 })
	void aServerErrorOrAnOverloadIsUnavailable(int status) {
		FakeProviders.ANTHROPIC.failWith(status);
		FakeProviders.OPENAI.failWith(status);

		assertThat(failure(anthropic()).kind()).isEqualTo(Kind.UNAVAILABLE);
		assertThat(failure(openAi()).kind()).isEqualTo(Kind.UNAVAILABLE);
	}

	@Test
	void theGatewayCutsASlowCallAtConnectPlusRead() {
		FakeProviders.OPENAI.delayBy(6000);
		ProviderGateway gateway = new ProviderGateway(properties);
		try {
			long started = System.nanoTime();
			ChatProvider provider = clients.forUser(openAi(), ApiKey.of(KEY), "m");
			assertThatThrownBy(() -> gateway.ask(provider, p -> new ProviderGateway.Prepared<>(REQUEST, null)))
					.isInstanceOfSatisfying(ProviderException.class, ex -> assertThat(ex.kind()).isEqualTo(Kind.TIMEOUT));
			assertThat((System.nanoTime() - started) / 1_000_000).isLessThan(5000);
		}
		finally {
			gateway.destroy();
		}
	}

	// ---- the key check -------------------------------------------------------------------------

	@Test
	void theCheckReadsTheModelListWithEachProtocolsHeaderAndCostsNoCompletion() {
		assertThat(clients.check(openAi(), ApiKey.of(KEY), "m")).isEqualTo(ProviderClients.Check.VALID);
		assertThat(clients.check(gemini(), ApiKey.of(KEY), "m")).isEqualTo(ProviderClients.Check.VALID);
		assertThat(clients.check(anthropic(), ApiKey.of(KEY), "m")).isEqualTo(ProviderClients.Check.VALID);

		LoggedRequest openAiCheck = FakeProviders.OPENAI.allRequests().getLast();
		assertThat(openAiCheck.getMethod().getName()).isEqualTo("GET");
		assertThat(openAiCheck.getUrl()).isEqualTo("/v1/models");
		assertThat(openAiCheck.getHeader("Authorization")).isEqualTo("Bearer " + KEY);
		LoggedRequest geminiCheck = FakeProviders.GEMINI.allRequests().getLast();
		assertThat(geminiCheck.getUrl()).isEqualTo("/v1beta/models?pageSize=1");
		assertThat(geminiCheck.getHeader("x-goog-api-key")).isEqualTo(KEY);
		assertThat(geminiCheck.containsHeader("Authorization")).isFalse();
		LoggedRequest anthropicCheck = FakeProviders.ANTHROPIC.allRequests().getLast();
		assertThat(anthropicCheck.getUrl()).isEqualTo("/v1/models?limit=1");
		assertThat(anthropicCheck.getHeader("x-api-key")).isEqualTo(KEY);
		assertThat(anthropicCheck.getHeader("anthropic-version")).isEqualTo("2026-10-21");
		assertThat(FakeProviders.totalRequests()).isZero(); // no completion was asked
	}

	@Test
	void aRefusedKeyIsInvalidForEveryProtocol() {
		for (FakeProviders.Server server : List.of(FakeProviders.OPENAI, FakeProviders.GEMINI, FakeProviders.ANTHROPIC, FakeProviders.COHERE)) {
			server.rejectKey(KEY);
		}

		assertThat(clients.check(openAi(), ApiKey.of(KEY), "m")).isEqualTo(ProviderClients.Check.INVALID);
		assertThat(clients.check(gemini(), ApiKey.of(KEY), "m")).isEqualTo(ProviderClients.Check.INVALID);
		assertThat(clients.check(anthropic(), ApiKey.of(KEY), "m")).isEqualTo(ProviderClients.Check.INVALID);
		assertThat(clients.check(cohere(), ApiKey.of(KEY), "m")).isEqualTo(ProviderClients.Check.INVALID);
	}

	@Test
	void aProviderWithAPublicModelListIsCheckedWithAOneLineCompletion() {
		assertThat(clients.check(cohere(), ApiKey.of(KEY), "command-x")).isEqualTo(ProviderClients.Check.VALID);

		assertThat(FakeProviders.COHERE.requestCount()).isEqualTo(1);
		String body = FakeProviders.COHERE.lastRequest().getBodyAsString();
		assertThat(body).contains("\"max_tokens\":16").contains("\"model\":\"command-x\"");
		assertThat(FakeProviders.COHERE.lastRequest().getHeader("Authorization")).isEqualTo("Bearer " + KEY);

		FakeProviders.COHERE.failWith(404); // the model the user typed does not exist
		assertThat(clients.check(cohere(), ApiKey.of(KEY), "nope")).isEqualTo(ProviderClients.Check.MODEL_REJECTED);
	}

	@Test
	void aDownProviderIsUnreachableAndARateLimitedOneStillProvesTheKey() {
		FakeProviders.OPENAI.failEverythingWith(503);
		assertThat(clients.check(openAi(), ApiKey.of(KEY), "m")).isEqualTo(ProviderClients.Check.UNREACHABLE);

		FakeProviders.COHERE.failWith(429);
		assertThat(clients.check(cohere(), ApiKey.of(KEY), "m")).isEqualTo(ProviderClients.Check.VALID);
	}
}
