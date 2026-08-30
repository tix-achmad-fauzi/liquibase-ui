package io.github.liquibaseui.core.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class RedactionSanitizerTest {

  @Test
  void redact_whenMessageContainsSecrets_masksSensitiveValues() {
    String input = "password=abc123 token=xyz jdbc:postgresql://user:pw@localhost:5432/orders";
    String redacted = RedactionSanitizer.redact(input);

    assertThat(redacted).contains("password=***");
    assertThat(redacted).contains("token=***");
    assertThat(redacted).contains("jdbc:postgresql://***@localhost:5432/orders");
    assertThat(redacted).doesNotContain("abc123");
    assertThat(redacted).doesNotContain("xyz");
  }
}
