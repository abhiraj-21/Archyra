package com.abhiraj.archyra.ai;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

class AiPropertiesTest {

	@Configuration(proxyBeanMethods = false)
	@EnableConfigurationProperties(AiProperties.class)
	static class Config {
	}

	private final ApplicationContextRunner runner = new ApplicationContextRunner().withUserConfiguration(Config.class)
			.withPropertyValues("archyra.ai.embedding.model-uri=file:m.onnx", "archyra.ai.embedding.tokenizer-uri=file:t.json");

	@Test
	void bindsEverythingAndKeepsTheDocumentedDefaults() {
		runner.run(context -> {
			AiProperties ai = context.getBean(AiProperties.class);
			assertThat(ai.timeout().total()).isEqualTo(Duration.ofSeconds(60));
			assertThat(ai.answer().maxOutputTokens()).isEqualTo(1024);
			assertThat(ai.answer().defaultMaxContextTokens()).isEqualTo(4000);
			assertThat(ai.retrieval().vectorTopK()).isEqualTo(12);
			assertThat(ai.limits().messagesPerConversation()).isEqualTo(100);
			assertThat(ai.embedding().batchSize()).isEqualTo(32);
		});
	}

	@Test
	void startupNeedsNoProviderKeyAtAll() {
		runner.run(context -> assertThat(context).hasNotFailed());
	}

	@Test
	void anInvalidValueFailsStartup() {
		runner.withPropertyValues("archyra.ai.chunk.max-per-analysis=0").run(context -> assertThat(context).hasFailed());
		runner.withPropertyValues("archyra.ai.retrieval.min-similarity=3").run(context -> assertThat(context).hasFailed());
		runner.withPropertyValues("archyra.ai.limits.messages-per-conversation=1").run(context -> assertThat(context).hasFailed());
		runner.withPropertyValues("archyra.ai.answer.default-max-context-tokens=10").run(context -> assertThat(context).hasFailed());
	}
}
