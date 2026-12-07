package com.abhiraj.archyra.ai.chat;

import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * A question that is still PENDING at startup was never answered (the server stopped while its provider was being asked).
 * Like {@code AnalysisRecovery}, it is removed, with a conversation that was created only for it. Nothing was charged, so
 * nothing is refunded (a question charged under the old weekly allowance stays counted in its old, unused row). Running
 * this again is always safe. Single instance assumed.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class ChatRecovery {

	private final ChatMessageRepository messages;
	private final ChatTransactions transactions;

	@EventListener(ApplicationReadyEvent.class)
	void onStartup() {
		recoverPending();
	}

	/** Removes every PENDING question; returns how many there were. */
	int recoverPending() {
		int recovered = 0;
		for (ChatMessage pending : messages.findPending()) {
			try {
				transactions.discard(pending.getConversationId(), pending.getId(), true);
				recovered++;
			}
			catch (RuntimeException ex) {
				log.error("Could not remove pending question {} ({})", pending.getId(), ex.getClass().getSimpleName());
			}
		}
		if (recovered > 0) {
			log.warn("Removed {} questions that were interrupted by a restart", recovered);
		}
		return recovered;
	}
}
