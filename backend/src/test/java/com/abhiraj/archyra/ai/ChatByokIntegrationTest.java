package com.abhiraj.archyra.ai;

import static com.abhiraj.archyra.ai.FakeProviders.ANTHROPIC;
import static com.abhiraj.archyra.ai.FakeProviders.GEMINI;
import static com.abhiraj.archyra.ai.FakeProviders.OPENAI;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MvcResult;

import com.abhiraj.archyra.user.User;

/**
 * Ask AI with the user's own key ("bring your own key"): without a key chat is locked and nothing is sent; with one, each
 * question goes to that user's provider with that user's key and nowhere else; a provider failure is reported to the user
 * (never retried elsewhere) and only a refused key is marked INVALID; and nothing is charged or counted.
 */
@ExtendWith(OutputCaptureExtension.class)
@TestPropertySource(properties = { "archyra.ai.timeout.connect=1s", "archyra.ai.timeout.read=3s", "archyra.ai.timeout.total=30s" })
class ChatByokIntegrationTest extends ChatIntegrationSupport {

	// ---- no key ------------------------------------------------------------------------------

	@Test
	void withoutAKeyIndexingWorksButChatIsLockedAndNothingIsSentOrStored() throws Exception {
		Ready shop = readyShopWithoutKey(); // the index went READY: indexing needs no key

		MvcResult result = chat(shop.user(), shop.analysisId(), PLACE_QUESTION);

		assertThat(result.getResponse().getStatus()).isEqualTo(409);
		assertThat(code(result)).isEqualTo("AI_KEY_REQUIRED");
		assertThat(FakeProviders.totalRequests()).isZero();
		assertThat(storedMessages(shop.analysisId())).isZero();
		assertThat(conversationRows(shop.analysisId())).isZero();
		// the rest of Ask AI still works: the index and conversations
		assertThat(indexStatus(shop.user(), shop.analysisId())).isEqualTo("READY");
		assertThat(postAs(shop.user(), "/api/v1/analyses/" + shop.analysisId() + "/conversations").getResponse().getStatus()).isEqualTo(201);
	}

	@Test
	void removingTheKeyLocksChatAgain() throws Exception {
		Ready shop = readyShop();
		ask(shop.user(), shop.analysisId(), q("Before removing the key"), null);

		deleteAs(shop.user(), "/api/v1/ai/key");
		MvcResult result = chat(shop.user(), shop.analysisId(), q("After removing the key"));

		assertThat(code(result)).isEqualTo("AI_KEY_REQUIRED");
		assertThat(GEMINI.requestCount()).isEqualTo(1);
	}

	@Test
	void anOffTopicQuestionNeverReachesTheProviderEvenWithAKey() throws Exception {
		Ready shop = readyShop();

		MvcResult refused = chat(shop.user(), shop.analysisId(), "Write me a poem about autumn");

		assertThat(code(refused)).isEqualTo("QUESTION_NOT_ANSWERABLE");
		assertThat(FakeProviders.totalRequests()).isZero();
	}

	// ---- whose key goes where ----------------------------------------------------------------

	@Test
	void eachQuestionReachesTheAskersOwnProviderWithTheAskersOwnKeyOnly() throws Exception {
		Ready alice = readyShop(newUser());
		Ready bob = readyShop(newUser());
		saveKey(bob.user(), "anthropic"); // readyShop saved a Gemini key: Bob switches to Anthropic
		GEMINI.reset();
		ANTHROPIC.reset();

		String aliceAnswer = ask(alice.user(), alice.analysisId(), q("Alice asks"), null);
		String bobAnswer = ask(bob.user(), bob.analysisId(), q("Bob asks"), null);

		assertThat((String) read(aliceAnswer, "$.provider")).isEqualTo("gemini");
		assertThat((String) read(aliceAnswer, "$.providerName")).isEqualTo("Gemini");
		assertThat((String) read(bobAnswer, "$.provider")).isEqualTo("anthropic");
		assertThat((String) read(bobAnswer, "$.providerName")).isEqualTo("Anthropic (Claude)");
		assertThat(GEMINI.keys()).containsOnly(keyOf(alice.user(), "gemini"));
		assertThat(ANTHROPIC.keys()).containsOnly(keyOf(bob.user(), "anthropic"));
		assertThat(keyLastUsed(alice.user())).isNotNull();
		assertThat(keyLastUsed(bob.user())).isNotNull();
	}

	private java.sql.Timestamp keyLastUsed(User user) {
		return jdbc.queryForObject("SELECT last_used_at FROM ai_user_keys WHERE user_id = ?", java.sql.Timestamp.class, user.getId());
	}

	@Test
	void oneUsersRateLimitOrRefusedKeyHasNoEffectOnAnother() throws Exception {
		Ready alice = readyShop();
		Ready bob = readyShop();
		GEMINI.rejectKey(keyOf(alice.user(), "gemini"));

		assertThat(code(chat(alice.user(), alice.analysisId(), q("Alice with a revoked key")))).isEqualTo("AI_KEY_REJECTED");
		assertThat(keyStatus(alice.user())).isEqualTo("INVALID");
		assertThat(keyStatus(bob.user())).isEqualTo("VALID");
		assertThat(chat(bob.user(), bob.analysisId(), q("Bob is unaffected")).getResponse().getStatus()).isEqualTo(200);

		GEMINI.reset();
		GEMINI.rateLimitedFor(30);
		assertThat(code(chat(bob.user(), bob.analysisId(), q("Bob is rate limited")))).isEqualTo("PROVIDER_RATE_LIMITED");
		GEMINI.reset();
		Ready carol = readyShop();
		assertThat(chat(carol.user(), carol.analysisId(), q("Carol right after")).getResponse().getStatus()).isEqualTo(200); // no shared cool-down
		assertThat(chat(bob.user(), bob.analysisId(), q("Bob right after")).getResponse().getStatus()).isEqualTo(200);
	}

	// ---- failures ----------------------------------------------------------------------------

	@Test
	void aRefusedKeyIsMarkedInvalidAndTheNextQuestionIsRefusedWithoutAProviderCallUntilItIsFixed() throws Exception {
		Ready shop = readyShop();
		GEMINI.rejectKey(keyOf(shop.user(), "gemini"));

		MvcResult first = chat(shop.user(), shop.analysisId(), q("With a revoked key"));

		assertThat(first.getResponse().getStatus()).isEqualTo(409);
		assertThat(code(first)).isEqualTo("AI_KEY_REJECTED");
		assertThat(first.getResponse().getContentAsString()).contains("Update it in Settings").doesNotContain(FakeProviders.ERROR_BODY_MARKER);
		assertThat(keyStatus(shop.user())).isEqualTo("INVALID");
		int calls = GEMINI.requestCount();

		assertThat(code(chat(shop.user(), shop.analysisId(), q("Again")))).isEqualTo("AI_KEY_REJECTED");
		assertThat(GEMINI.requestCount()).isEqualTo(calls);

		GEMINI.reset();
		saveKey(shop.user(), "gemini"); // a fixed key unlocks chat
		assertThat(chat(shop.user(), shop.analysisId(), q("Fixed")).getResponse().getStatus()).isEqualTo(200);
	}

	@ParameterizedTest(name = "{0} {1} -> {2}")
	@CsvSource({
			"429, retry, PROVIDER_RATE_LIMITED",
			"429, none, PROVIDER_RATE_LIMITED",
			"429, quota, PROVIDER_QUOTA_EXHAUSTED",
			"402, none, PROVIDER_QUOTA_EXHAUSTED",
			"500, none, PROVIDER_UNAVAILABLE",
			"503, none, PROVIDER_UNAVAILABLE",
			"404, none, PROVIDER_UNAVAILABLE" })
	void everyProviderFailureIsReportedToTheUserNeverRetriedElsewhereAndLeavesTheKeyValid(int status, String variant, String expected)
			throws Exception {
		User user = newUser();
		Ready shop = readyShop(user);
		saveKey(user, "openai");
		if ("retry".equals(variant)) {
			OPENAI.rateLimitedFor(42);
		}
		else if ("quota".equals(variant)) {
			OPENAI.failWithBody(status, "{\"error\":{\"message\":\"" + FakeProviders.ERROR_BODY_MARKER + "\",\"type\":\"insufficient_quota\",\"code\":\"insufficient_quota\"}}");
		}
		else {
			OPENAI.failWith(status);
		}

		MvcResult result = chat(user, shop.analysisId(), q("A question that fails " + status + variant));

		assertThat(code(result)).isEqualTo(expected);
		assertThat(result.getResponse().getContentAsString()).doesNotContain(FakeProviders.ERROR_BODY_MARKER).doesNotContain(keyOf(user, "openai"))
				.doesNotContain("A question that fails");
		if ("retry".equals(variant)) {
			assertThat(result.getResponse().getStatus()).isEqualTo(429);
			assertThat(result.getResponse().getHeader("Retry-After")).isEqualTo("42");
		}
		else if (status == 429) {
			assertThat(result.getResponse().getHeader("Retry-After")).isNull();
		}
		assertThat(OPENAI.requestCount()).isEqualTo(1); // one attempt
		FakeProviders.BY_PROVIDER.forEach((id, server) -> {
			if (!id.equals("openai")) {
				assertThat(server.requestCount()).as(id).isZero(); // never another provider
			}
		});
		assertThat(keyStatus(user)).isEqualTo("VALID");
		assertThat(storedMessages(shop.analysisId())).isZero();
		assertThat(conversationRows(shop.analysisId())).isZero();
	}

	@Test
	void aProviderThatTakesTooLongIsUnavailable() throws Exception {
		Ready shop = readyShop();
		GEMINI.delayBy(12_000); // longer than connect + read (4 s in this class)

		long started = System.nanoTime();
		MvcResult result = chat(shop.user(), shop.analysisId(), q("Slow"));

		assertThat(code(result)).isEqualTo("PROVIDER_UNAVAILABLE");
		assertThat((System.nanoTime() - started) / 1_000_000).isLessThan(9_000);
		assertThat(keyStatus(shop.user())).isEqualTo("VALID");
	}

	// ---- nothing is counted ------------------------------------------------------------------

	@Test
	void questionsAreNeverCountedAndUsageHasNoAskAiRow() throws Exception {
		Ready shop = readyShop();
		for (int i = 0; i < 3; i++) {
			ask(shop.user(), shop.analysisId(), q("Question " + i), null);
		}

		assertThat(usageTypes(shop.user())).containsExactly("REPOSITORY_ANALYSIS");
		assertThat(jdbc.queryForObject("SELECT count(*) FROM user_usage WHERE user_id = ? AND usage_type = 'AI_QUERY'", Integer.class,
				shop.user().getId())).isZero();
		assertThat(jdbc.queryForObject("SELECT count(*) FROM chat_messages m JOIN conversations c ON c.id = m.conversation_id "
				+ "WHERE c.analysis_id = ? AND (m.quota_charged OR m.quota_refunded)", Integer.class, shop.analysisId())).isZero();
	}

	@Test
	void theKeyIsInNoResponseAndNoLogAndTheCacheIsPerProviderAndModel(CapturedOutput output) throws Exception {
		Ready shop = readyShop();
		String key = keyOf(shop.user(), "gemini");
		String first = ask(shop.user(), shop.analysisId(), PLACE_QUESTION, null);
		String cached = ask(shop.user(), shop.analysisId(), PLACE_QUESTION, null);
		assertThat((Boolean) read(cached, "$.cached")).isTrue();

		saveKey(shop.user(), "groq"); // another provider: the cached Gemini answer is not reused
		String fresh = ask(shop.user(), shop.analysisId(), PLACE_QUESTION, null);

		assertThat((Boolean) read(fresh, "$.cached")).isFalse();
		assertThat((String) read(fresh, "$.provider")).isEqualTo("groq");
		for (String body : List.of(first, cached, fresh)) {
			assertThat(body).doesNotContain(key).doesNotContain(keyOf(shop.user(), "groq"));
		}
		String messages = getAs(shop.user(), "/api/v1/conversations/" + read(first, "$.conversationId") + "/messages").getResponse()
				.getContentAsString();
		assertThat(messages).doesNotContain(key);
		assertThat(output.getAll()).doesNotContain(key).doesNotContain(keyOf(shop.user(), "groq"));
	}
}
