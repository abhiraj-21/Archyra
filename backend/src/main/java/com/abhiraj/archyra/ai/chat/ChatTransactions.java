package com.abhiraj.archyra.ai.chat;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.abhiraj.archyra.ai.AiProperties;
import com.abhiraj.archyra.common.AiRuleException;

import lombok.RequiredArgsConstructor;

/**
 * The short transactions of a question: nothing here is held while retrieval or the model run. Nothing is charged (the
 * user pays their own provider), but the question is still stored as PENDING before the provider is called, so a
 * conversation answers one question at a time and its history never holds an unanswered question.
 *
 * <ul>
 *   <li>{@link #begin}: create the conversation if there is none, and insert the user message as PENDING.</li>
 *   <li>{@link #complete}: the assistant message, the user message ANSWERED, the conversation touched.</li>
 *   <li>{@link #discard}: a question that was never answered: the PENDING message goes, and the conversation too if it was
 *       created for it and holds nothing else. Idempotent.</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
class ChatTransactions {

	/** The still PENDING question. */
	record Pending(UUID conversationId, UUID userMessageId, boolean createdConversation) {
	}

	/** What was stored for an answer. */
	record Saved(UUID conversationId, UUID assistantMessageId) {
	}

	private final ConversationRepository conversations;
	private final ChatMessageRepository messages;
	private final AiProperties properties;
	private final Clock clock;

	@Transactional
	Pending begin(UUID userId, UUID analysisId, UUID conversationId, String message) {
		Instant now = clock.instant();
		Conversation conversation = conversationFor(userId, analysisId, conversationId, message, now);
		ChatMessage question = messages.save(ChatMessage.user(conversation.getId(), message, MessageStatus.PENDING, now));
		return new Pending(conversation.getId(), question.getId(), conversationId == null);
	}

	@Transactional
	Saved complete(Pending pending, String answer, String sourcesJson, String provider) {
		if (messages.markAnswered(pending.userMessageId()) == 0) {
			throw new IllegalStateException("The question disappeared before its answer was stored");
		}
		Conversation conversation = conversations.findById(pending.conversationId())
				.orElseThrow(() -> new IllegalStateException("The conversation disappeared before the answer was stored"));
		Instant now = clock.instant();
		ChatMessage reply = messages.save(ChatMessage.assistant(conversation.getId(), answer, sourcesJson, provider, false, now));
		conversation.touch(now);
		return new Saved(conversation.getId(), reply.getId());
	}

	/** A cache hit: both messages are stored, no provider is called. */
	@Transactional
	Saved storeCached(UUID userId, UUID analysisId, UUID conversationId, String message, String answer, String sourcesJson, String provider) {
		Instant now = clock.instant();
		Conversation conversation = conversationFor(userId, analysisId, conversationId, message, now);
		messages.save(ChatMessage.user(conversation.getId(), message, MessageStatus.ANSWERED, now));
		ChatMessage reply = messages.save(ChatMessage.assistant(conversation.getId(), answer, sourcesJson, provider, true,
				now.plus(1, ChronoUnit.MILLIS)));
		conversation.touch(now.plus(1, ChronoUnit.MILLIS));
		return new Saved(conversation.getId(), reply.getId());
	}

	@Transactional
	void discard(UUID conversationId, UUID userMessageId, boolean deleteConversationIfEmpty) {
		messages.deletePending(userMessageId);
		if (deleteConversationIfEmpty && messages.countAll(conversationId) == 0) {
			conversations.deleteAllByIdIn(List.of(conversationId));
		}
	}

	private Conversation conversationFor(UUID userId, UUID analysisId, UUID conversationId, String message, Instant now) {
		if (conversationId == null) {
			if (conversations.countByAnalysisIdAndUserId(analysisId, userId) >= properties.limits().conversationsPerAnalysis()) {
				throw AiRuleException.tooManyConversations();
			}
			return conversations.save(Conversation.create(analysisId, userId, Conversation.titleOf(message), now));
		}
		Conversation conversation = conversations.findByIdAndUserId(conversationId, userId)
				.filter(found -> found.getAnalysisId().equals(analysisId))
				.orElseThrow(AiRuleException::conversationNotFound);
		if (Conversation.DEFAULT_TITLE.equals(conversation.getTitle()) && messages.countVisible(conversationId) == 0) {
			conversation.retitle(Conversation.titleOf(message)); // the title comes from the first question
		}
		return conversation;
	}
}
