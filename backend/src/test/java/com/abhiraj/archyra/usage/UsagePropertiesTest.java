package com.abhiraj.archyra.usage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

class UsagePropertiesTest {

	@Configuration(proxyBeanMethods = false)
	@EnableConfigurationProperties(UsageProperties.class)
	static class Config {
	}

	private static final String SECRET = "archyra-test-only-usage-ledger-secret-0123456789";
	private static final String LIMITS = "archyra.usage.free-tier.repository-analysis-limit=3";

	private final ApplicationContextRunner runner = new ApplicationContextRunner().withUserConfiguration(Config.class)
			.withPropertyValues("archyra.usage.ledger-secret=" + SECRET);

	@Test
	void theBoundLimitIsReturned() {
		runner.withPropertyValues("archyra.usage.free-tier.repository-analysis-limit=7").run(context -> {
			UsageProperties properties = context.getBean(UsageProperties.class);
			assertThat(properties.freeLimit(UsageType.REPOSITORY_ANALYSIS)).isEqualTo(7);
		});
	}

	@Test
	void zeroIsAValidLimit() {
		runner.withPropertyValues("archyra.usage.free-tier.repository-analysis-limit=0").run(context -> assertThat(context).hasNotFailed());
	}

	@Test
	void aNegativeMissingOrNonNumericLimitFailsStartup() {
		runner.withPropertyValues("archyra.usage.free-tier.repository-analysis-limit=-1").run(context -> assertThat(context).hasFailed());
		runner.run(context -> assertThat(context).hasFailed());
		runner.withPropertyValues("archyra.usage.free-tier.repository-analysis-limit=many").run(context -> assertThat(context).hasFailed());
	}

	@Test
	void startupNeedsNoAskAiLimitAndAnOldOneIsIgnored() {
		runner.withPropertyValues(LIMITS, "archyra.usage.free-tier.ai-query-limit=15", "archyra.usage.reset-zone=Asia/Kolkata")
				.run(context -> assertThat(context).hasNotFailed());
	}

	@Test
	void everyMeteredTypeHasALimitAndTheRetiredOneHasNone() {
		UsageProperties properties = new UsageProperties(new UsageProperties.FreeTier(4), SECRET);

		for (UsageType type : UsageType.meteredTypes()) {
			assertThat(properties.freeLimit(type)).isNotNegative();
		}
		assertThatThrownBy(() -> properties.freeLimit(UsageType.AI_QUERY)).isInstanceOf(IllegalArgumentException.class);
		assertThat(UsageType.meteredTypes()).containsExactly(UsageType.REPOSITORY_ANALYSIS);
	}

	@Test
	void theLedgerSecretIsRequired() {
		new ApplicationContextRunner().withUserConfiguration(Config.class).withPropertyValues(LIMITS)
				.run(context -> assertThat(context).hasFailed());
		new ApplicationContextRunner().withUserConfiguration(Config.class).withPropertyValues(LIMITS, "archyra.usage.ledger-secret=   ")
				.run(context -> assertThat(context).hasFailed());
	}

	@Test
	void aShortOrObviouslyWeakLedgerSecretFailsStartup() {
		for (String weak : new String[] { "too-short", "0123456789012345678901234567890", "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa" }) {
			new ApplicationContextRunner().withUserConfiguration(Config.class).withPropertyValues(LIMITS, "archyra.usage.ledger-secret=" + weak)
					.run(context -> assertThat(context).hasFailed());
		}
	}

	@Test
	void aLongEnoughLedgerSecretIsAcceptedAndNeverPrinted() {
		new ApplicationContextRunner().withUserConfiguration(Config.class).withPropertyValues(LIMITS, "archyra.usage.ledger-secret=" + SECRET)
				.run(context -> {
					assertThat(context).hasNotFailed();
					assertThat(context.getBean(UsageProperties.class).toString()).doesNotContain(SECRET);
				});
	}
}
