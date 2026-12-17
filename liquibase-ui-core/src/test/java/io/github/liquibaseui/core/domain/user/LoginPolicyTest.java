package io.github.liquibaseui.core.domain.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class LoginPolicyTest {

  private static final Instant LAST_FAILURE = Instant.parse("2026-12-09T10:00:00Z");
  private final LoginPolicy policy = LoginPolicy.defaults();

  @Test
  void nextAttemptAllowedAt_belowThreshold_isNotThrottled() {
    assertThat(policy.nextAttemptAllowedAt(0, null)).isNull();
    assertThat(policy.nextAttemptAllowedAt(2, LAST_FAILURE)).isNull();
    assertThat(policy.nextAttemptAllowedAt(5, null)).isNull();
  }

  @Test
  void nextAttemptAllowedAt_fromThreshold_doublesDelayUpToMax() {
    assertThat(policy.nextAttemptAllowedAt(3, LAST_FAILURE)).isEqualTo(LAST_FAILURE.plusSeconds(1));
    assertThat(policy.nextAttemptAllowedAt(4, LAST_FAILURE)).isEqualTo(LAST_FAILURE.plusSeconds(2));
    assertThat(policy.nextAttemptAllowedAt(8, LAST_FAILURE)).isEqualTo(LAST_FAILURE.plusSeconds(32));
    assertThat(policy.nextAttemptAllowedAt(9, LAST_FAILURE)).isEqualTo(LAST_FAILURE.plusSeconds(60));
    assertThat(policy.nextAttemptAllowedAt(500, LAST_FAILURE)).isEqualTo(LAST_FAILURE.plusSeconds(60));
  }

  @Test
  void constructor_whenThresholdsInvalid_rejects() {
    assertThatThrownBy(() -> new LoginPolicy(0, Duration.ofSeconds(60), 10, Duration.ofMinutes(15)))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new LoginPolicy(3, Duration.ofSeconds(60), 3, Duration.ofMinutes(15)))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new LoginPolicy(3, Duration.ZERO, 10, Duration.ofMinutes(15)))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new LoginPolicy(3, Duration.ofSeconds(60), 10, Duration.ofSeconds(-1)))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
