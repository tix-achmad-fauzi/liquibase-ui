package io.github.liquibaseui.store.vault;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.liquibaseui.core.domain.project.CredentialId;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class EncryptedSecretStoreTest {

  @TempDir
  Path tempDir;

  @Test
  void putAndGet_whenUnlocked_encryptsAtRestAndDecryptsInMemory() throws Exception {
    TestClock clock = new TestClock(Instant.parse("2026-01-01T00:00:00Z"));
    Path vaultPath = tempDir.resolve("vault.enc");
    EncryptedSecretStore store = new EncryptedSecretStore(vaultPath, clock);
    CredentialId id = CredentialId.random();

    store.unlock("master-password".toCharArray(), Duration.ofMinutes(5));
    store.put(id, "super-secret".toCharArray());

    char[] loaded = store.get(id).orElseThrow();
    String vaultContent = Files.readString(vaultPath);

    assertThat(new String(loaded)).isEqualTo("super-secret");
    assertThat(vaultContent).doesNotContain("super-secret");
  }

  @Test
  void get_whenCiphertextTampered_throwsError() throws Exception {
    TestClock clock = new TestClock(Instant.parse("2026-01-01T00:00:00Z"));
    Path vaultPath = tempDir.resolve("vault.enc");
    EncryptedSecretStore store = new EncryptedSecretStore(vaultPath, clock);
    CredentialId id = CredentialId.random();

    store.unlock("master-password".toCharArray(), Duration.ofMinutes(5));
    store.put(id, "super-secret".toCharArray());

    String content = Files.readString(vaultPath);
    Files.writeString(vaultPath, content.replace("ciphertext\" : \"", "ciphertext\" : \"AA"));

    EncryptedSecretStore reloaded = new EncryptedSecretStore(vaultPath, clock);
    reloaded.unlock("master-password".toCharArray(), Duration.ofMinutes(5));

    assertThatThrownBy(() -> reloaded.get(id))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("could not be decrypted");
  }

  @Test
  void isUnlocked_whenInactivityExceeded_autoLocks() {
    TestClock clock = new TestClock(Instant.parse("2026-01-01T00:00:00Z"));
    Path vaultPath = tempDir.resolve("vault.enc");
    EncryptedSecretStore store = new EncryptedSecretStore(vaultPath, clock);

    store.unlock("master-password".toCharArray(), Duration.ofSeconds(30));
    assertThat(store.isUnlocked()).isTrue();

    clock.advance(Duration.ofSeconds(31));
    assertThat(store.isUnlocked()).isFalse();
  }

  private static final class TestClock extends Clock {

    private Instant now;

    private TestClock(Instant now) {
      this.now = now;
    }

    void advance(Duration duration) {
      now = now.plus(duration);
    }

    @Override
    public ZoneId getZone() {
      return ZoneId.of("UTC");
    }

    @Override
    public Clock withZone(ZoneId zone) {
      return this;
    }

    @Override
    public Instant instant() {
      return now;
    }
  }
}
