package com.abhiraj.archyra.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import com.abhiraj.archyra.user.User;
import com.jayway.jsonpath.JsonPath;

import tools.jackson.databind.json.JsonMapper;

/**
 * One real provider with a real key ("bring your own key"). Opt-in, never part of the default suite: it needs
 * {@code ARCHYRA_AI_LIVE_TESTS=true}, {@code ARCHYRA_AI_LIVE_PROVIDER} (a provider id of {@code GET /ai/providers}, for
 * example {@code openai} or {@code anthropic}) and {@code ARCHYRA_AI_LIVE_KEY} (that provider's key; never printed), and it
 * spends one key check and one question of that account.
 *
 * <pre>ARCHYRA_AI_LIVE_TESTS=true ARCHYRA_AI_LIVE_PROVIDER=anthropic ARCHYRA_AI_LIVE_KEY=... ./mvnw test -Dtest=AiLiveSmokeTest</pre>
 *
 * It checks what the fake servers cannot: that the configured base URL, model id, headers and request format are accepted by
 * the real service, that the key check passes, and that a real answer to a real question survives grounding.
 */
@EnabledIfEnvironmentVariable(named = "ARCHYRA_AI_LIVE_TESTS", matches = "true")
class AiLiveSmokeTest extends AiIntegrationSupport {

	private static final JsonMapper JSON = JsonMapper.builder().build();

	@Test
	void aRealKeyIsAcceptedAndARealQuestionGetsAGroundedAnswer() throws Exception {
		String provider = System.getenv("ARCHYRA_AI_LIVE_PROVIDER");
		String key = System.getenv("ARCHYRA_AI_LIVE_KEY");
		assumeTrue(provider != null && !provider.isBlank() && key != null && !key.isBlank(),
				"set ARCHYRA_AI_LIVE_PROVIDER and ARCHYRA_AI_LIVE_KEY to run the live test");
		User owner = newUser();

		MvcResult saved = mockMvc.perform(put("/api/v1/ai/key").header("Authorization", bearer(owner)).contentType(MediaType.APPLICATION_JSON)
				.content(JSON.writeValueAsString(Map.of("provider", provider, "apiKey", key)))).andReturn();
		assertThat(saved.getResponse().getStatus()).as("the real key check of " + provider).isEqualTo(200);
		assertThat(saved.getResponse().getContentAsString()).doesNotContain(key);

		UUID id = analyzeCompleted(owner, SHOP);
		awaitIndexStatus(owner, id, "READY");
		MvcResult result = mockMvc.perform(post("/api/v1/analyses/" + id + "/chat").header("Authorization", bearer(owner))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"message\":\"What does the place method of DefaultOrderService do, and which repository does it use?\"}")).andReturn();

		String body = result.getResponse().getContentAsString();
		assertThat(result.getResponse().getStatus()).as(body).isEqualTo(200);
		String answer = JsonPath.read(body, "$.answer");
		List<Map<String, Object>> sources = JsonPath.read(body, "$.sources");
		System.out.println("LIVE SMOKE TEST: provider=" + provider + ", answer of " + answer.length() + " characters, " + sources.size() + " verified sources");
		assertThat(answer).isNotBlank().doesNotContain("<think>").doesNotContain("<repository_context>");
		assertThat((String) JsonPath.read(body, "$.provider")).isEqualTo(provider);
		assertThat(sources).as("a real answer to a question about named code cites at least one verified source").isNotEmpty();
		assertThat(body).doesNotContain(key);
	}
}
