package com.abhiraj.archyra.ai.key;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.abhiraj.archyra.ai.key.AiKeyDtos.AdminProviderView;
import com.abhiraj.archyra.user.AdminUserService;

import lombok.RequiredArgsConstructor;

/**
 * {@code GET /api/v1/admin/ai/providers}, ADMIN only (the route rule, re-checked in the database): the providers users may
 * bring a key for, with how many users have a key for each and how many of those are INVALID. Never key material.
 */
@RestController
@RequestMapping("/api/v1/admin/ai/providers")
@RequiredArgsConstructor
class AdminAiProvidersController {

	private final AiKeyService keys;
	private final AdminUserService admins;

	@GetMapping
	List<AdminProviderView> list() {
		admins.requireActiveAdmin();
		return keys.adminView();
	}
}
