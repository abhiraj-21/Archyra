package com.abhiraj.archyra.ai.llm;

/**
 * One provider client, built for one request from the user's own key ({@link ProviderClients#forUser}). Nothing else in
 * the application talks to a provider: questions go through {@link ProviderGateway}.
 */
public interface ChatProvider {

	/** The configured id, for example {@code groq}. */
	String id();

	String displayName();

	/** The most context, in estimated tokens, that fits this provider's limits. */
	int contextBudgetTokens();

	/** One call, no retries. @throws ProviderException when there is no answer */
	LlmAnswer chat(LlmRequest request);
}
