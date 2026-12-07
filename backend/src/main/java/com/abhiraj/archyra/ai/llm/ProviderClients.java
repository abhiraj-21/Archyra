package com.abhiraj.archyra.ai.llm;

import java.net.http.HttpClient;
import java.util.List;

import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.abhiraj.archyra.ai.AiProperties;
import com.abhiraj.archyra.ai.llm.ProviderSettings.Protocol;
import com.abhiraj.archyra.ai.llm.ProviderSettings.Validation;

/**
 * Builds a provider client for one request from a user's key, and checks a pasted key against its provider. The key goes
 * only to the provider it was saved for, at the base URL in the server's configuration. One shared HTTP client (no key
 * in it); the key travels in the headers of each request and is never kept by this class.
 */
@Component
public class ProviderClients {

	/** What a key check found. */
	public enum Check {
		/** The provider accepted the key (a rate limit or an empty account still means the key itself is good). */
		VALID,
		/** 401/403 (Gemini: 400 on a key read): the key is wrong or revoked. */
		INVALID,
		/** The key works but the provider refused the model (a model the user typed). */
		MODEL_REJECTED,
		/** No answer: network, timeout, 5xx. Nothing can be said about the key. */
		UNREACHABLE
	}

	private final AiProperties properties;
	private final RestClient client;

	ProviderClients(AiProperties properties) {
		this.properties = properties;
		HttpClient http = HttpClient.newBuilder().connectTimeout(properties.timeout().connect()).version(HttpClient.Version.HTTP_1_1).build();
		JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(http);
		factory.setReadTimeout(properties.timeout().read());
		this.client = RestClient.builder().requestFactory(factory).build();
	}

	/** A client of {@code settings} that sends {@code key} and asks {@code model}. Builds nothing on the network. */
	public ChatProvider forUser(ProviderSettings settings, ApiKey key, String model) {
		return switch (settings.protocol()) {
			case GEMINI -> new GeminiChatProvider(settings, key, model, properties);
			case ANTHROPIC -> new AnthropicChatProvider(settings, key, model, client);
			case OPENAI -> new OpenAiCompatibleChatProvider(settings, key, model, client);
		};
	}

	/**
	 * One cheap real call with the key: the provider's model list (or another authenticated read) where that needs a key, a
	 * one-line completion where the list is public. Never retried, never logged beyond the outcome.
	 */
	public Check check(ProviderSettings settings, ApiKey key, String model) {
		try {
			if (settings.validation() == Validation.COMPLETION) {
				if (settings.protocol() != Protocol.OPENAI) {
					forUser(settings, key, model).chat(new LlmRequest("Reply with OK.", List.of(), "OK?"));
				}
				else {
					new OpenAiCompatibleChatProvider(settings, key, model, client).ping();
				}
			}
			else {
				read(settings, key);
			}
			return Check.VALID;
		}
		catch (ProviderException ex) {
			return switch (ex.kind()) {
				case AUTH -> Check.INVALID;
				case RATE_LIMITED, QUOTA -> Check.VALID;
				case OTHER -> settings.validation() == Validation.MODELS ? Check.INVALID : Check.MODEL_REJECTED;
				case NOT_FOUND -> settings.validation() == Validation.COMPLETION ? Check.MODEL_REJECTED : Check.UNREACHABLE;
				case EMPTY -> Check.VALID;
				case UNAVAILABLE, TIMEOUT -> Check.UNREACHABLE;
			};
		}
	}

	/**
	 * A GET of the validation path with the key as the protocol sends it. A GET carries no body, so a 400 here can only be
	 * about the key (Gemini answers an unknown key with 400 {@code INVALID_ARGUMENT}); it is classified as {@code OTHER}
	 * and read as INVALID by {@link #check}.
	 */
	private void read(ProviderSettings settings, ApiKey key) {
		try {
			client.get().uri(settings.base() + settings.validationPath()).headers(headers -> {
				headers.setAccept(List.of(MediaType.APPLICATION_JSON));
				switch (settings.protocol()) {
					case GEMINI -> headers.set("x-goog-api-key", key.reveal().strip());
					case ANTHROPIC -> AnthropicChatProvider.headers(headers, settings, key);
					case OPENAI -> headers.setBearerAuth(key.reveal().strip());
				}
			}).exchange((req, res) -> {
				int status = res.getStatusCode().value();
				if (status < 200 || status >= 300) {
					throw OpenAiCompatibleChatProvider.failure(settings.id(), status, res.getHeaders(), res.getBody());
				}
				return null;
			});
		}
		catch (ProviderException ex) {
			throw ex;
		}
		catch (RuntimeException ex) {
			throw ProviderErrors.classify(settings.id(), ex);
		}
	}
}
