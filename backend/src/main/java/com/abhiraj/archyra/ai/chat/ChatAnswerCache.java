package com.abhiraj.archyra.ai.chat;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.abhiraj.archyra.ai.AiProperties;
import com.abhiraj.archyra.ai.llm.ChatTurn;
import com.abhiraj.archyra.ai.retrieval.QuestionIntent;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

/**
 * Answers that were already given. The key is the analysis, the normalised question, the history that would be sent, the
 * version of the index, the question's intent (overview or specific) and the provider and model that would answer, so the
 * same question in the same situation is a hit, a re-indexed analysis is not, and a user who switched provider or model gets
 * a fresh answer. Never a key or any part of one. A hit calls no provider. Only successful, grounded answers are stored, never failures. The key is a hash: no question text is
 * kept as a key. Single instance, in memory.
 */
@Component
class ChatAnswerCache {

	record Entry(String answer, List<ChatSource> sources, String provider) {
	}

	private final Cache<String, Entry> entries;

	ChatAnswerCache(AiProperties properties) {
		this.entries = Caffeine.newBuilder().expireAfterWrite(properties.cache().ttl()).maximumSize(properties.cache().maxEntries()).build();
	}

	Optional<Entry> get(String key) {
		return Optional.ofNullable(entries.getIfPresent(key));
	}

	void put(String key, Entry entry) {
		entries.put(key, entry);
	}

	/** The key of a question as an overview or a specific one: an overview answer is never reused for a specific question. */
	static String key(UUID analysisId, String message, List<ChatTurn> history, String indexVersion, QuestionIntent intent,
			String providerAndModel) {
		MessageDigest digest = sha256();
		update(digest, analysisId.toString());
		update(digest, normalise(message));
		update(digest, indexVersion);
		update(digest, intent.name());
		update(digest, providerAndModel);
		for (ChatTurn turn : history) {
			update(digest, turn.role().name());
			update(digest, turn.content());
		}
		return HexFormat.of().formatHex(digest.digest());
	}

	static String key(UUID analysisId, String message, List<ChatTurn> history, String indexVersion, QuestionIntent intent) {
		return key(analysisId, message, history, indexVersion, intent, "");
	}

	static String key(UUID analysisId, String message, List<ChatTurn> history, String indexVersion) {
		return key(analysisId, message, history, indexVersion, QuestionIntent.SPECIFIC);
	}

	/** Case and runs of whitespace do not make a different question. */
	static String normalise(String message) {
		return message.strip().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
	}

	private static void update(MessageDigest digest, String part) {
		byte[] bytes = part.getBytes(StandardCharsets.UTF_8);
		digest.update(Integer.toString(bytes.length).getBytes(StandardCharsets.UTF_8));
		digest.update((byte) ':');
		digest.update(bytes);
	}

	private static MessageDigest sha256() {
		try {
			return MessageDigest.getInstance("SHA-256");
		}
		catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException(ex);
		}
	}
}
