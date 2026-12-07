package com.abhiraj.archyra.ai.key;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.support.TransactionTemplate;

import com.abhiraj.archyra.ai.ChatIntegrationSupport;
import com.abhiraj.archyra.ai.FakeProviders;
import com.abhiraj.archyra.user.AccountDeletionService;
import com.abhiraj.archyra.user.Role;
import com.abhiraj.archyra.user.User;
import com.jayway.jsonpath.JsonPath;

/**
 * {@code /api/v1/ai}: the user's own provider key, against the fake providers. A key is checked with its provider before it
 * is saved, stored encrypted, never returned or logged, replaced and deleted only by its owner, and removed with the account.
 */
@ExtendWith(OutputCaptureExtension.class)
class AiKeyIntegrationTest extends ChatIntegrationSupport {

	@Autowired
	AccountDeletionService accountDeletion;
	@Autowired
	TransactionTemplate transactions;

	private MvcResult keyOfCaller(User user) throws Exception {
		return getAs(user, "/api/v1/ai/key");
	}

	private static String body(MvcResult result) throws Exception {
		return result.getResponse().getContentAsString();
	}

	@Test
	void theProvidersComeFromTheServerWithTheirKeyLinksAndNoProviderThatNeedsMoreThanAKey() throws Exception {
		MvcResult result = getAs(newUser(), "/api/v1/ai/providers");

		assertThat(result.getResponse().getStatus()).isEqualTo(200);
		List<String> ids = JsonPath.read(body(result), "$[*].id");
		assertThat(ids).contains("anthropic", "openai", "gemini", "groq", "openrouter", "zai", "cohere", "nvidia-nim", "llm7", "kilo", "gonka")
				.doesNotContain("cloudflare", "ovh");
		List<String> urls = JsonPath.read(body(result), "$[*].keyUrl");
		assertThat(urls).allSatisfy(url -> assertThat(url).startsWith("https://"));
		List<String> names = JsonPath.read(body(result), "$[*].displayName");
		assertThat(names).isSortedAccordingTo(String.CASE_INSENSITIVE_ORDER);
		assertThat(JsonPath.<List<String>> read(body(result), "$[?(@.id=='anthropic')].defaultModel")).containsExactly("claude-haiku-5-5");
		assertThat(JsonPath.<List<String>> read(body(result), "$[?(@.id=='openai')].defaultModel")).containsExactly("gpt-6-luna");
	}

	@ParameterizedTest
	@ValueSource(strings = { "openai", "anthropic", "gemini", "groq", "openrouter", "cohere" })
	void aKeyIsCheckedWithItsOwnProviderThenSavedAndNeverReturned(String provider) throws Exception {
		User user = newUser();
		String key = keyOf(user, provider);

		MvcResult saved = putKey(user, provider, "  " + key + "  ", null);

		assertThat(saved.getResponse().getStatus()).as(body(saved)).isEqualTo(200);
		assertThat((Boolean) JsonPath.read(body(saved), "$.configured")).isTrue();
		assertThat((String) JsonPath.read(body(saved), "$.provider")).isEqualTo(provider);
		assertThat((String) JsonPath.read(body(saved), "$.displayName")).isNotBlank();
		assertThat((String) JsonPath.read(body(saved), "$.last4")).isEqualTo(key.substring(key.length() - 4));
		assertThat((String) JsonPath.read(body(saved), "$.status")).isEqualTo("VALID");
		assertThat((Object) JsonPath.read(body(saved), "$.lastCheckedAt")).isNotNull();
		assertThat(body(saved)).doesNotContain(key.substring(0, key.length() - 4));
		assertThat(body(keyOfCaller(user))).isEqualTo(body(saved));
		// the key went to its own provider, and only there
		assertThat(FakeProviders.BY_PROVIDER.get(provider).keys()).containsOnly(key);
		FakeProviders.BY_PROVIDER.forEach((id, server) -> {
			if (!id.equals(provider)) {
				assertThat(server.keys()).doesNotContain(key);
			}
		});
		// stored encrypted: the row holds neither the key nor its text
		Map<String, Object> row = jdbc.queryForMap("SELECT * FROM ai_user_keys WHERE user_id = ?", user.getId());
		assertThat(new String((byte[]) row.get("ciphertext"), StandardCharsets.ISO_8859_1)).doesNotContain(key);
		assertThat(row.values().stream().map(String::valueOf)).noneMatch(value -> value.contains(key));
		assertThat((byte[]) row.get("iv")).hasSize(12);
		assertThat(row.get("key_version")).isEqualTo(1);
	}

	@Test
	void aRefusedKeyIsA400AndNothingIsSavedOrReplaced() throws Exception {
		User user = newUser();
		saveKey(user, "gemini");
		String before = body(keyOfCaller(user));
		FakeProviders.OPENAI.rejectKey("sk-refused-key-0000");

		MvcResult refused = putKey(user, "openai", "sk-refused-key-0000", null);

		assertThat(refused.getResponse().getStatus()).isEqualTo(400);
		assertThat(code(refused)).isEqualTo("INVALID_API_KEY");
		assertThat(body(refused)).doesNotContain("sk-refused").doesNotContain(FakeProviders.ERROR_BODY_MARKER);
		assertThat(body(keyOfCaller(user))).isEqualTo(before); // the Gemini key is untouched
	}

	@Test
	void anUnreachableProviderIsA502AndNothingIsSaved() throws Exception {
		User user = newUser();
		FakeProviders.GROQ.failEverythingWith(503);

		MvcResult result = putKey(user, "groq", keyOf(user, "groq"), null);

		assertThat(result.getResponse().getStatus()).isEqualTo(502);
		assertThat(code(result)).isEqualTo("PROVIDER_UNREACHABLE");
		assertThat((Boolean) JsonPath.read(body(keyOfCaller(user)), "$.configured")).isFalse();
		assertThat(keyStatus(user)).isNull();
	}

	@Test
	void aModelTheProviderRefusesIsA400AndNothingIsSaved() throws Exception {
		User user = newUser();
		FakeProviders.COHERE.failWith(404);

		MvcResult result = putKey(user, "cohere", keyOf(user, "cohere"), "no-such-model");

		assertThat(result.getResponse().getStatus()).isEqualTo(400);
		assertThat(code(result)).isEqualTo("INVALID_MODEL");
		assertThat(keyStatus(user)).isNull();
	}

	@Test
	void badInputIsRefusedBeforeAnyProviderIsAskedAndNeverEchoed() throws Exception {
		User user = newUser();
		String[][] cases = { { "cloudflare", "a-perfectly-fine-key", null }, { "openai", "short", null },
				{ "openai", "has a space inside it", null }, { "openai", "x".repeat(513), null }, { "openai", "fine-key-123456", "bad model!" },
				{ "openai", "fine-key-123456", "../etc" }, { null, "fine-key-123456", null } };
		for (String[] input : cases) {
			MvcResult result = putKey(user, input[0], input[1], input[2]);
			assertThat(result.getResponse().getStatus()).as(String.join(",", String.valueOf(input[0]), input[1])).isEqualTo(400);
			assertThat(code(result)).isEqualTo("VALIDATION_ERROR");
			assertThat(body(result)).doesNotContain(input[1]);
		}
		FakeProviders.BY_PROVIDER.values().forEach(server -> assertThat(server.allRequests()).isEmpty());
	}

	@Test
	void aNewKeyReplacesTheOldOneWithItsModelAndDeletingRemovesIt() throws Exception {
		User user = newUser();
		saveKey(user, "gemini");

		MvcResult replaced = putKey(user, "anthropic", keyOf(user, "anthropic"), "claude-sonnet-5-5");

		assertThat((String) JsonPath.read(body(replaced), "$.provider")).isEqualTo("anthropic");
		assertThat((String) JsonPath.read(body(replaced), "$.model")).isEqualTo("claude-sonnet-5-5");
		assertThat(jdbc.queryForObject("SELECT count(*) FROM ai_user_keys WHERE user_id = ?", Integer.class, user.getId())).isEqualTo(1);

		assertThat(deleteAs(user, "/api/v1/ai/key").getResponse().getStatus()).isEqualTo(204);
		assertThat((Boolean) JsonPath.read(body(keyOfCaller(user)), "$.configured")).isFalse();
		assertThat(deleteAs(user, "/api/v1/ai/key").getResponse().getStatus()).isEqualTo(204); // idempotent
	}

	@Test
	void testingRecordsWhatTheProviderSaysNowAndAnUnreachableProviderChangesNothing() throws Exception {
		User user = newUser();
		assertThat(code(postAs(user, "/api/v1/ai/key/test"))).isEqualTo("AI_KEY_REQUIRED");
		saveKey(user, "openai");

		FakeProviders.OPENAI.rejectKey(keyOf(user, "openai"));
		MvcResult rejected = postAs(user, "/api/v1/ai/key/test");
		assertThat(rejected.getResponse().getStatus()).isEqualTo(200);
		assertThat((String) JsonPath.read(body(rejected), "$.status")).isEqualTo("INVALID");

		FakeProviders.OPENAI.reset();
		FakeProviders.OPENAI.failEverythingWith(500);
		MvcResult down = postAs(user, "/api/v1/ai/key/test");
		assertThat(down.getResponse().getStatus()).isEqualTo(502);
		assertThat(code(down)).isEqualTo("PROVIDER_UNREACHABLE");
		assertThat(keyStatus(user)).isEqualTo("INVALID");

		FakeProviders.OPENAI.reset();
		MvcResult fixed = postAs(user, "/api/v1/ai/key/test");
		assertThat((String) JsonPath.read(body(fixed), "$.status")).isEqualTo("VALID");
	}

	@Test
	void everyoneOnlyEverSeesAndChangesTheirOwnKey() throws Exception {
		User alice = newUser();
		User bob = newUser();
		saveKey(alice, "openai");
		saveKey(bob, "groq");

		assertThat((String) JsonPath.read(body(keyOfCaller(bob)), "$.provider")).isEqualTo("groq");
		assertThat(body(keyOfCaller(bob))).doesNotContain(alice.getId().toString());
		assertThat(deleteAs(alice, "/api/v1/ai/key").getResponse().getStatus()).isEqualTo(204);
		assertThat(keyStatus(bob)).isEqualTo("VALID"); // Alice's delete never reaches Bob's key
		FakeProviders.GROQ.reset();
		postAs(alice, "/api/v1/ai/key/test"); // Alice has none: nothing of Bob's is tested
		assertThat(FakeProviders.GROQ.allRequests()).isEmpty();
	}

	@Test
	void anUnauthenticatedOrUnverifiedCallerIsRefused() throws Exception {
		assertThat(mockMvc.perform(get("/api/v1/ai/key")).andReturn().getResponse().getStatus()).isEqualTo(401);
		assertThat(mockMvc.perform(get("/api/v1/ai/providers")).andReturn().getResponse().getStatus()).isEqualTo(401);
		assertThat(mockMvc.perform(post("/api/v1/ai/key/test")).andReturn().getResponse().getStatus()).isEqualTo(401);
		User unverified = userService.registerIfAbsent("ai-unverified-" + java.util.UUID.randomUUID() + "@example.com", "U",
				passwordEncoder.encode("irrelevant"), Instant.now()).orElseThrow();

		MvcResult result = putKey(unverified, "openai", "sk-some-key-12345", null);

		assertThat(result.getResponse().getStatus()).isEqualTo(403);
		assertThat(code(result)).isEqualTo("EMAIL_NOT_VERIFIED");
		assertThat(FakeProviders.OPENAI.allRequests()).isEmpty();
	}

	@Test
	void theKeyNeverReachesALogOnSuccessOrFailure(CapturedOutput output) throws Exception {
		User user = newUser();
		String key = keyOf(user, "anthropic");
		saveKey(user, "anthropic");
		postAs(user, "/api/v1/ai/key/test");
		FakeProviders.ANTHROPIC.rejectKey(key);
		postAs(user, "/api/v1/ai/key/test");
		putKey(user, "anthropic", key, null);
		FakeProviders.ANTHROPIC.reset();
		FakeProviders.ANTHROPIC.failEverythingWith(503);
		putKey(user, "anthropic", key, null);
		deleteAs(user, "/api/v1/ai/key");

		assertThat(output.getAll()).contains("AI key of user " + user.getId()).doesNotContain(key)
				.doesNotContain(key.substring(0, 20)).doesNotContain(FakeProviders.ERROR_BODY_MARKER);
	}

	@Test
	void deletingTheAccountDeletesItsKey() throws Exception {
		User user = newUser();
		saveKey(user, "gemini");

		AccountDeletionService.Deleted deleted = transactions.execute(status -> accountDeletion.delete(user.getId(), "127.0.0.1"));
		accountDeletion.afterDeletion(deleted);

		assertThat(jdbc.queryForObject("SELECT count(*) FROM ai_user_keys WHERE user_id = ?", Integer.class, user.getId())).isZero();
	}

	@Test
	void administratorsSeeCountsPerProviderAndNeverKeyMaterial() throws Exception {
		User admin = newUser();
		admin.setRole(Role.ADMIN);
		admin = userService.save(admin);
		User valid = newUser();
		User invalid = newUser();
		saveKey(valid, "zai");
		saveKey(invalid, "zai");
		FakeProviders.ZAI.rejectKey(keyOf(invalid, "zai"));
		postAs(invalid, "/api/v1/ai/key/test");

		MvcResult result = getAs(admin, "/api/v1/admin/ai/providers");

		assertThat(result.getResponse().getStatus()).isEqualTo(200);
		Map<String, Object> zai = JsonPath.<List<Map<String, Object>>> read(body(result), "$[?(@.id=='zai')]").getFirst();
		assertThat(((Number) zai.get("usersWithKey")).longValue()).isGreaterThanOrEqualTo(2);
		assertThat(((Number) zai.get("invalidKeys")).longValue()).isGreaterThanOrEqualTo(1);
		assertThat(body(result)).doesNotContain(keyOf(valid, "zai")).doesNotContain(keyOf(invalid, "zai")).doesNotContain("last4")
				.doesNotContain("ciphertext");
		assertThat(getAs(valid, "/api/v1/admin/ai/providers").getResponse().getStatus()).isEqualTo(403);
	}
}
