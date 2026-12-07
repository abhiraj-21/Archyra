package com.abhiraj.archyra.ai.llm;

import java.time.Duration;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Function;

import org.springframework.beans.factory.DisposableBean;
import org.springframework.stereotype.Component;

import com.abhiraj.archyra.ai.AiProperties;

import lombok.extern.slf4j.Slf4j;

/**
 * The only way to a chat model. Since "bring your own key" a question goes to exactly one provider, the one the user chose,
 * with the user's key: one attempt, no retries, no failover to another provider (that would spend the user's money
 * somewhere they did not choose), and no state shared between users (one user's 429 never affects another).
 *
 * <p>The call is cut at {@code min(timeout.total, connect + read)} by the gateway itself, because the Gemini SDK's own
 * timeout did not cut a slow call. The prompt is built for the provider's context budget by the caller's function.
 * Nothing here logs a prompt, an answer or a key.
 */
@Slf4j
@Component
public class ProviderGateway implements DisposableBean {

	/** What the caller prepared for the provider: the request, and whatever it needs back afterwards (the numbered context). */
	public record Prepared<T>(LlmRequest request, T attachment) {
	}

	/** The answer and what was prepared for it. */
	public record Result<T>(LlmAnswer answer, T attachment) {
	}

	private final AiProperties properties;
	private final ExecutorService calls = Executors.newVirtualThreadPerTaskExecutor();

	ProviderGateway(AiProperties properties) {
		this.properties = properties;
	}

	/**
	 * @throws ProviderException if the provider did not answer (its kind says why)
	 */
	public <T> Result<T> ask(ChatProvider provider, Function<ChatProvider, Prepared<T>> prepare) {
		Prepared<T> prepared = prepare.apply(provider);
		long started = System.nanoTime();
		try {
			LlmAnswer answer = call(provider, prepared.request(), limit());
			log.info("Provider {} answered in {} ms", provider.id(), millisSince(started));
			return new Result<>(answer, prepared.attachment());
		}
		catch (ProviderException ex) {
			log.info("Provider {} failed ({}) after {} ms", provider.id(), ex.kind(), millisSince(started));
			throw ex;
		}
	}

	private Duration limit() {
		Duration cap = properties.timeout().connect().plus(properties.timeout().read());
		Duration total = properties.timeout().total();
		return total.compareTo(cap) < 0 ? total : cap;
	}

	private LlmAnswer call(ChatProvider provider, LlmRequest request, Duration limit) {
		Future<LlmAnswer> future = calls.submit(() -> provider.chat(request));
		try {
			return future.get(limit.toMillis(), TimeUnit.MILLISECONDS);
		}
		catch (TimeoutException ex) {
			future.cancel(true);
			throw new ProviderException(provider.id(), ProviderException.Kind.TIMEOUT, null, ex);
		}
		catch (InterruptedException ex) {
			future.cancel(true);
			Thread.currentThread().interrupt();
			throw new ProviderException(provider.id(), ProviderException.Kind.OTHER, null, ex);
		}
		catch (ExecutionException ex) {
			throw ProviderErrors.classify(provider.id(), ex.getCause() == null ? ex : ex.getCause());
		}
	}

	private static long millisSince(long startedNanos) {
		return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedNanos);
	}

	@Override
	public void destroy() {
		calls.shutdownNow();
	}
}
