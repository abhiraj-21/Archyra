package com.abhiraj.archyra.ai.llm;

/**
 * One block {@code archyra.ai.providers.<id>.*}, exactly as configured. Every field may be missing (null): the
 * {@link ProviderCatalog} resolves defaults and validates. There is no key here: since "bring your own key" every user
 * pastes their own, and the server holds none.
 *
 * @param protocol         {@code openai} (the default: OpenAI chat completions), {@code gemini} (Google AI Studio) or
 *                         {@code anthropic} (the Messages API)
 * @param enabled          false takes the provider off the list users choose from
 * @param baseUrl          fixed on the server, never taken from a user (no SSRF surface)
 * @param model            the default model id; a user may override it with their own (checked against a pattern)
 * @param maxContextTokens the context budget of a prompt for this provider, in estimated tokens
 * @param maxOutputTokens  the answer's token cap for this provider (default {@code archyra.ai.answer.max-output-tokens})
 * @param maxTokensField   the request field of that cap: {@code max_tokens} (the default) or {@code max_completion_tokens}
 *                         (OpenAI's current models)
 * @param temperature      false leaves {@code temperature} out of the request (reasoning models refuse it)
 * @param reasoningEffort  sent as {@code reasoning_effort} when not blank
 * @param extraBody        a JSON object merged into the request body (for example {@code {"thinking":{"type":"disabled"}}})
 * @param validation       how a pasted key is checked: {@code models} (a GET of {@code validation-path}, costs nothing) or
 *                         {@code completion} (a one-line completion, for providers whose model list is public)
 * @param validationPath   the GET path below the base URL for {@code models} (default {@code /models})
 * @param apiVersion       the {@code anthropic-version} header of the Anthropic protocol
 * @param keyUrl           where a user creates a key, shown in the UI
 * @param freeTierNote     one short sentence about the provider's free tier or terms, shown in the UI (optional)
 */
public record ProviderConfig(String protocol, Boolean enabled, String displayName, String baseUrl, String model,
		Integer maxContextTokens, Integer maxOutputTokens, String maxTokensField, Boolean temperature, String reasoningEffort,
		String extraBody, String validation, String validationPath, String apiVersion, String keyUrl, String freeTierNote) {
}
