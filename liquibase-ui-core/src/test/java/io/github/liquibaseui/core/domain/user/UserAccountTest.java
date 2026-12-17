package io.github.liquibaseui.core.domain.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class UserAccountTest {

  private static final Instant NOW = Instant.parse("2026-12-09T10:00:00Z");

  @Test
  void constructor_whenUsernameNotNormalized_rejects() {
    assertThatThrownBy(() -> UserAccount.create("Alice", "hash", Role.ADMIN)).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> UserAccount.create("al", "hash", Role.ADMIN)).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void constructor_whenThemeOrHashInvalid_rejects() {
    UserAccount account = UserAccount.create("alice", "hash", Role.ADMIN);

    assertThatThrownBy(() -> account.withThemeId("blue")).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> account.withPasswordHash(" ")).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> account.withLoginFailures(-1, null, null)).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void normalizeUsername_trimsAndLowerCases() {
    assertThat(UserAccount.normalizeUsername("  Alice.Ops ")).isEqualTo("alice.ops");
    assertThat(UserAccount.normalizeUsername(null)).isEmpty();
  }

  @Test
  void isLockedAt_distinguishesNoLockTimedLockAndAdminUnlock() {
    UserAccount account = UserAccount.create("alice", "hash", Role.OPERATOR);

    assertThat(account.isLockedAt(NOW)).isFalse();
    UserAccount timed = account.withLoginFailures(10, NOW, NOW.plusSeconds(60));
    assertThat(timed.isLockedAt(NOW)).isTrue();
    assertThat(timed.isLockedAt(NOW.plusSeconds(60))).isFalse();
    assertThat(timed.requiresAdminUnlock()).isFalse();
    UserAccount adminUnlock = account.withLoginFailures(10, NOW, UserAccount.LOCKED_UNTIL_ADMIN_UNLOCK);
    assertThat(adminUnlock.isLockedAt(NOW.plusSeconds(1_000_000_000L))).isTrue();
    assertThat(adminUnlock.requiresAdminUnlock()).isTrue();
    assertThat(adminUnlock.withLoginStateCleared().isLockedAt(NOW)).isFalse();
  }

  @Test
  void toString_neverContainsPasswordHash() {
    UserAccount account = UserAccount.create("alice", "$argon2id$v=19$secret-hash", Role.ADMIN);

    assertThat(account.toString()).contains("alice").doesNotContain("argon2id").doesNotContain("secret-hash");
  }
}
