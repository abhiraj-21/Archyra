package com.abhiraj.archyra.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.neo4j.core.Neo4jClient;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MvcResult;

import com.abhiraj.archyra.user.User;
import com.jayway.jsonpath.JsonPath;

import tools.jackson.databind.json.JsonMapper;

/**
 * Chat tests: {@link AiIntegrationSupport} plus the fake provider servers ({@link FakeProviders}): every configured provider's
 * base URL points at its fake, so the server holds no key and every question goes out with the asking user's own key. A
 * ready shop ({@link #readyShop()}) comes with a Gemini key saved for its user through the real {@code PUT /ai/key} (a
 * different key per user); {@link #readyShopWithoutKey()} has none. A subclass overrides what it needs with its own
 * {@code @TestPropertySource}.
 */
public abstract class ChatIntegrationSupport extends AiIntegrationSupport {

	protected static final String PLACE = "method:com.example.shop.service.DefaultOrderService#place(OrderRequest)";
	protected static final String PLACE_INTERFACE = "method:com.example.shop.service.OrderService#place(OrderRequest)";
	protected static final String PLACE_QUESTION = "What does `place` do?";
	private static final JsonMapper JSON = JsonMapper.builder().build();

	@Autowired
	protected Neo4jClient neo4j;

	@DynamicPropertySource
	static void fakeProviders(DynamicPropertyRegistry registry) {
		FakeProviders.BY_PROVIDER.forEach((id, server) -> registry.add("archyra.ai.providers." + id + ".base-url", server::baseUrl));
	}

	@BeforeEach
	void freshFakeProviders() {
		FakeProviders.resetAll();
	}

	/** A key unique to the user (and the provider), so a test can tell whose key reached a provider. */
	protected static String keyOf(User user, String provider) {
		return "test-" + provider + "-key-" + user.getId();
	}

	protected MvcResult putKey(User user, String provider, String apiKey, String model) throws Exception {
		Map<String, Object> body = new java.util.HashMap<>();
		body.put("provider", provider);
		body.put("apiKey", apiKey);
		if (model != null) {
			body.put("model", model);
		}
		return mockMvc.perform(put("/api/v1/ai/key").header("Authorization", bearer(user)).contentType(MediaType.APPLICATION_JSON)
				.content(JSON.writeValueAsString(body))).andReturn();
	}

	/** Saves {@link #keyOf}{@code (user, provider)} for the user; asserts the 200. */
	protected void saveKey(User user, String provider) throws Exception {
		MvcResult result = putKey(user, provider, keyOf(user, provider), null);
		assertThat(result.getResponse().getStatus()).as(result.getResponse().getContentAsString()).isEqualTo(200);
	}

	/**
	 * An ordinary question about the sample shop, made unique by {@code tag}. A question must be about the repository to be answered
	 * (an unrelated one is refused with 422 before anything is charged), so tests that only need "a question" use this: it names
	 * {@code OrderController}, which retrieval always finds.
	 */
	protected static String q(String tag) {
		return "What does OrderController do? " + tag;
	}

	protected static String chatPath(UUID analysisId) {
		return "/api/v1/analyses/" + analysisId + "/chat";
	}

	protected MvcResult chat(User user, UUID analysisId, String message) throws Exception {
		return chat(user, analysisId, message, null);
	}

	protected MvcResult chat(User user, UUID analysisId, String message, String conversationId) throws Exception {
		Map<String, Object> body = new java.util.HashMap<>();
		body.put("message", message);
		if (conversationId != null) {
			body.put("conversationId", conversationId);
		}
		return mockMvc.perform(post(chatPath(analysisId)).header("Authorization", bearer(user))
				.contentType(MediaType.APPLICATION_JSON).content(JSON.writeValueAsString(body))).andReturn();
	}

	/** A question that is answered: asserts the 200 and returns the body. */
	protected String ask(User user, UUID analysisId, String message, String conversationId) throws Exception {
		MvcResult result = chat(user, analysisId, message, conversationId);
		assertThat(result.getResponse().getStatus()).as(result.getResponse().getContentAsString()).isEqualTo(200);
		return result.getResponse().getContentAsString();
	}

	protected static <T> T read(String json, String path) {
		return JsonPath.read(json, path);
	}

	protected static String code(MvcResult result) throws Exception {
		return JsonPath.read(result.getResponse().getContentAsString(), "$.code");
	}

	/** A user with a completed, READY analysis of the sample shop. */
	protected record Ready(User user, UUID analysisId) {
	}

	protected Ready readyShop() throws Exception {
		return readyShop(newUser());
	}

	/** A completed, READY analysis of {@code url} for {@code user} (a fixture URL of {@link AiIntegrationSupport}). */
	protected Ready ready(User user, String url) throws Exception {
		UUID id = analyzeCompleted(user, url);
		awaitIndexStatus(user, id, "READY");
		if (keyStatus(user) == null) {
			saveKey(user, "gemini");
		}
		return new Ready(user, id);
	}

	/** The stored status of the user's key, or null without one (straight from the table). */
	protected String keyStatus(User user) {
		List<String> found = jdbc.queryForList("SELECT status FROM ai_user_keys WHERE user_id = ?", String.class, user.getId());
		return found.isEmpty() ? null : found.getFirst();
	}

	/** A READY shop whose user has a Gemini key saved. */
	protected Ready readyShop(User user) throws Exception {
		Ready ready = readyShopWithoutKey(user);
		saveKey(user, "gemini");
		return ready;
	}

	protected Ready readyShopWithoutKey() throws Exception {
		return readyShopWithoutKey(newUser());
	}

	protected Ready readyShopWithoutKey(User user) throws Exception {
		UUID id = analyzeCompleted(user, SHOP);
		awaitIndexStatus(user, id, "READY");
		return new Ready(user, id);
	}

	/** The usage types {@code GET /usage} lists for the user. */
	protected List<String> usageTypes(User user) throws Exception {
		MvcResult usage = getAs(user, "/api/v1/usage");
		return JsonPath.read(usage.getResponse().getContentAsString(), "$.usage[*].usageType");
	}

	protected int storedMessages(UUID analysisId) {
		return jdbc.queryForObject("SELECT count(*) FROM chat_messages m JOIN conversations c ON c.id = m.conversation_id WHERE c.analysis_id = ?",
				Integer.class, analysisId);
	}

	protected int conversationRows(UUID analysisId) {
		return jdbc.queryForObject("SELECT count(*) FROM conversations WHERE analysis_id = ?", Integer.class, analysisId);
	}

	/** Deletes a node of the analysis from Neo4j, as if the graph had changed under a question. */
	protected void removeNode(UUID analysisId, String nodeId) {
		neo4j.query("MATCH (n {analysisId: $analysisId, nodeId: $nodeId}) DETACH DELETE n")
				.bind(analysisId.toString()).to("analysisId").bind(nodeId).to("nodeId").run();
	}
}
