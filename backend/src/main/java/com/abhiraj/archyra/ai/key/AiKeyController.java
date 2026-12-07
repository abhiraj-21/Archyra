package com.abhiraj.archyra.ai.key;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.abhiraj.archyra.ai.key.AiKeyDtos.KeyView;
import com.abhiraj.archyra.ai.key.AiKeyDtos.ProviderView;
import com.abhiraj.archyra.ai.key.AiKeyDtos.SaveKeyRequest;
import com.abhiraj.archyra.common.RateLimitedException;
import com.abhiraj.archyra.security.ClientIpResolver;
import com.abhiraj.archyra.security.CurrentUser;
import com.abhiraj.archyra.security.RateLimiter;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;

/**
 * {@code /api/v1/ai}: the caller's own AI provider key. Always the caller (no user id in any path). The two calls that
 * reach a provider with a key ({@code PUT /key} and {@code POST /key/test}) are rate limited per user <b>and</b> per IP, so
 * the server cannot be used as an oracle for testing stolen keys; the answers never say whether a key "looks like" a
 * provider's format, only what the provider said.
 */
@RestController
@RequestMapping("/api/v1/ai")
@RequiredArgsConstructor
class AiKeyController {

	private final AiKeyService keys;
	private final RateLimiter rateLimiter;
	private final ClientIpResolver clientIps;

	@GetMapping("/providers")
	List<ProviderView> providers() {
		return keys.providers();
	}

	@GetMapping("/key")
	KeyView key() {
		return keys.describe(caller());
	}

	@PutMapping("/key")
	KeyView save(@RequestBody SaveKeyRequest request, HttpServletRequest http) {
		UUID userId = caller();
		limit(userId, http);
		return keys.save(userId, request.provider(), request.apiKey(), request.model());
	}

	@PostMapping("/key/test")
	KeyView test(HttpServletRequest http) {
		UUID userId = caller();
		limit(userId, http);
		return keys.test(userId);
	}

	@DeleteMapping("/key")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void delete() {
		keys.delete(caller());
	}

	private void limit(UUID userId, HttpServletRequest http) {
		RateLimiter.Decision byUser = rateLimiter.tryConsume(RateLimiter.Rule.AI_KEY_USER, userId.toString());
		if (!byUser.allowed()) {
			throw new RateLimitedException(byUser.retryAfterSeconds());
		}
		RateLimiter.Decision byIp = rateLimiter.tryConsume(RateLimiter.Rule.AI_KEY_IP, clientIps.resolve(http));
		if (!byIp.allowed()) {
			throw new RateLimitedException(byIp.retryAfterSeconds());
		}
	}

	private static UUID caller() {
		return CurrentUser.id().orElseThrow(() -> new AuthenticationCredentialsNotFoundException("No signed-in user"));
	}
}
