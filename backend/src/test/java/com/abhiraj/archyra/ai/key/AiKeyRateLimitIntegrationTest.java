package com.abhiraj.archyra.ai.key;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MvcResult;

import com.abhiraj.archyra.ai.ChatIntegrationSupport;
import com.abhiraj.archyra.ai.FakeProviders;
import com.abhiraj.archyra.user.User;

/**
 * Saving and testing a key call the provider, so both are limited per user and per IP (the real default, 5 a minute), and
 * the server cannot be used to try stolen keys in bulk. Each test uses its own client address so the IP buckets do not mix.
 */
@TestPropertySource(properties = { "app.security.rate-limit.ai-key-per-user-per-minute=5", "app.security.rate-limit.ai-key-per-ip-per-minute=5" })
class AiKeyRateLimitIntegrationTest extends ChatIntegrationSupport {

	private MvcResult putFrom(User user, String ip, String key) throws Exception {
		return mockMvc.perform(put("/api/v1/ai/key").with(request -> {
			request.setRemoteAddr(ip);
			return request;
		}).header("Authorization", bearer(user)).contentType(MediaType.APPLICATION_JSON)
				.content("{\"provider\":\"groq\",\"apiKey\":\"" + key + "\"}")).andReturn();
	}

	private MvcResult testFrom(User user, String ip) throws Exception {
		return mockMvc.perform(post("/api/v1/ai/key/test").with(request -> {
			request.setRemoteAddr(ip);
			return request;
		}).header("Authorization", bearer(user))).andReturn();
	}

	@Test
	void theSixthSaveOrTestOfOneUserInAMinuteIsRefusedBeforeTheProviderIsAsked() throws Exception {
		User user = newUser();
		for (int i = 0; i < 3; i++) {
			assertThat(putFrom(user, "10.1.0." + i, "gsk-attempt-key-" + i).getResponse().getStatus()).isEqualTo(200);
		}
		for (int i = 3; i < 5; i++) {
			assertThat(testFrom(user, "10.1.0." + i).getResponse().getStatus()).isEqualTo(200);
		}
		int calls = FakeProviders.GROQ.allRequests().size();

		MvcResult limited = putFrom(user, "10.1.0.99", "gsk-attempt-key-6");

		assertThat(limited.getResponse().getStatus()).isEqualTo(429);
		assertThat(code(limited)).isEqualTo("RATE_LIMITED");
		assertThat(limited.getResponse().getHeader("Retry-After")).isNotNull();
		assertThat(FakeProviders.GROQ.allRequests()).hasSize(calls);
		assertThat(limited.getResponse().getContentAsString()).doesNotContain("gsk-attempt");
	}

	@Test
	void oneAddressCannotTryKeysThroughManyAccounts() throws Exception {
		String ip = "10.2.0.1";
		for (int i = 0; i < 5; i++) {
			User user = newUser();
			FakeProviders.GROQ.rejectKey("gsk-stolen-key-" + i);
			MvcResult result = putFrom(user, ip, "gsk-stolen-key-" + i);
			assertThat(result.getResponse().getStatus()).isEqualTo(400); // the provider said no; the answer says only that
			assertThat(code(result)).isEqualTo("INVALID_API_KEY");
		}
		int calls = FakeProviders.GROQ.allRequests().size();

		MvcResult limited = putFrom(newUser(), ip, "gsk-stolen-key-5");

		assertThat(limited.getResponse().getStatus()).isEqualTo(429);
		assertThat(FakeProviders.GROQ.allRequests()).hasSize(calls);
		assertThat(putFrom(newUser(), "10.2.0.2", "gsk-another-place-key").getResponse().getStatus()).isEqualTo(200);
	}
}
