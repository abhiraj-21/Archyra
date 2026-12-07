package com.abhiraj.archyra.usage;

import java.util.Arrays;
import java.util.List;

/**
 * What can be consumed. Every counter, limit and API entry works generically over the {@linkplain #metered() metered}
 * types, so a new category is one value here plus one limit in {@link UsageProperties}. {@code displayName} is what the
 * limit message says.
 */
public enum UsageType {

	REPOSITORY_ANALYSIS("repository analyses", true),

	/**
	 * Retired: Ask AI questions were a weekly allowance until "bring your own key" (each user now pays their own provider).
	 * The value stays so that existing {@code user_usage} and {@code usage_ledger} rows still read; it is never charged,
	 * limited, listed by {@code GET /usage}, recorded in or restored from the ledger.
	 */
	AI_QUERY("AI queries", false);

	private final String displayName;
	private final boolean metered;

	UsageType(String displayName, boolean metered) {
		this.displayName = displayName;
		this.metered = metered;
	}

	/** False for a retired type: kept only so stored rows can still be read. */
	public boolean metered() {
		return metered;
	}

	public String displayName() {
		return displayName;
	}

	/** The types that are counted, limited and shown, in declaration order. */
	public static List<UsageType> meteredTypes() {
		return Arrays.stream(values()).filter(UsageType::metered).toList();
	}
}
