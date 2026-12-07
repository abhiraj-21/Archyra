package com.abhiraj.archyra.ai.llm;

import java.util.ArrayList;
import java.util.List;

import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.google.genai.GoogleGenAiChatModel;
import org.springframework.ai.google.genai.GoogleGenAiChatOptions;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.core.retry.RetryTemplate;

import com.abhiraj.archyra.ai.AiProperties;
import com.abhiraj.archyra.ai.llm.ProviderException.Kind;
import com.google.genai.Client;
import com.google.genai.types.HttpOptions;
import com.google.genai.types.HttpRetryOptions;

/**
 * Gemini (Google AI Studio) through Spring AI's Google GenAI model, built here for one request with the user's key (sent
 * by the SDK as {@code x-goog-api-key}) and closed afterwards. No auto-configuration, so no default {@code ChatModel}
 * exists for other code to pick up. No retries at any layer.
 */
final class GeminiChatProvider implements ChatProvider {

	private static final double TEMPERATURE = 0.2;

	private final ProviderSettings settings;
	private final ApiKey key;
	private final String model;
	private final AiProperties properties;

	GeminiChatProvider(ProviderSettings settings, ApiKey key, String model, AiProperties properties) {
		this.settings = settings;
		this.key = key;
		this.model = model;
		this.properties = properties;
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
		HttpOptions http = HttpOptions.builder()
				.baseUrl(settings.baseUrl())
				.timeout((int) properties.timeout().read().toMillis())
				.retryOptions(HttpRetryOptions.builder().attempts(1).build()) // one attempt, no retries
				.build();
		try (Client client = Client.builder().apiKey(key.reveal().strip()).httpOptions(http).build()) {
			GoogleGenAiChatOptions options = GoogleGenAiChatOptions.builder()
					.model(model)
					.temperature(TEMPERATURE)
					.maxOutputTokens(settings.maxOutputTokens())
					.build();
			GoogleGenAiChatModel chatModel = GoogleGenAiChatModel.builder().genAiClient(client).options(options)
					.retryTemplate(new RetryTemplate(RetryPolicy.withMaxRetries(0))).build();
			ChatResponse response = chatModel.call(new Prompt(messages(request)));
			String text = AnswerText.clean(response == null || response.getResult() == null || response.getResult().getOutput() == null
					? null : response.getResult().getOutput().getText());
			if (text.isEmpty()) {
				throw new ProviderException(settings.id(), Kind.EMPTY, null, null);
			}
			return new LlmAnswer(text, settings.id());
		}
		catch (ProviderException ex) {
			throw ex;
		}
		catch (RuntimeException ex) {
			throw ProviderErrors.classify(settings.id(), ex);
		}
	}

	static List<Message> messages(LlmRequest request) {
		List<Message> messages = new ArrayList<>();
		messages.add(new SystemMessage(request.system()));
		for (ChatTurn turn : request.history()) {
			messages.add(turn.role() == ChatTurn.Role.USER ? new UserMessage(turn.content()) : new AssistantMessage(turn.content()));
		}
		messages.add(new UserMessage(request.userMessage()));
		return messages;
	}
}
