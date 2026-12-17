package io.github.liquibaseui.store.vault;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.liquibaseui.core.domain.project.CredentialId;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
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
    int entryCiphertext = content.lastIndexOf("ciphertext\" : \"") + "ciphertext\" : \"".length();
    Files.writeString(vaultPath, content.substring(0, entryCiphertext) + "AA" + content.substring(entryCiphertext));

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

  @Test
  void unlock_withWrongPassword_throwsTypedErrorAndStaysLocked() {
    Path vaultPath = tempDir.resolve("vault.enc");
    TestClock clock = new TestClock(Instant.parse("2026-01-01T00:00:00Z"));
    EncryptedSecretStore first = new EncryptedSecretStore(vaultPath, clock);
    first.unlock("master-password".toCharArray(), Duration.ofMinutes(5));

    EncryptedSecretStore restarted = new EncryptedSecretStore(vaultPath, clock);
    char[] wrong = "wrong-password".toCharArray();

    assertThatThrownBy(() -> restarted.unlock(wrong, Duration.ofMinutes(5)))
        .isInstanceOf(CoreException.class)
        .extracting(exception -> ((CoreException) exception).getCode())
        .isEqualTo(ErrorCode.VAULT_PASSWORD_INVALID);
    assertThat(restarted.isUnlocked()).isFalse();
    assertThat(wrong).as("password wiped").containsOnly('\0');
    restarted.unlock("master-password".toCharArray(), Duration.ofMinutes(5));
    assertThat(restarted.isUnlocked()).isTrue();
  }

  @Test
  void unlock_withWrongPasswordWhileUnlocked_keepsTheCurrentKey() {
    Path vaultPath = tempDir.resolve("vault.enc");
    EncryptedSecretStore store = new EncryptedSecretStore(vaultPath, new TestClock(Instant.parse("2026-01-01T00:00:00Z")));
    CredentialId id = CredentialId.random();
    store.unlock("master-password".toCharArray(), Duration.ofMinutes(5));
    store.put(id, "super-secret".toCharArray());

    assertThatThrownBy(() -> store.unlock("wrong-password".toCharArray(), Duration.ofMinutes(5)))
        .isInstanceOf(CoreException.class);

    assertThat(store.isUnlocked()).isTrue();
    assertThat(new String(store.get(id).orElseThrow())).isEqualTo("super-secret");
  }

  @Test
  void unlock_ofVaultWithoutVerifier_checksAnEntry_thenAddsAVerifier() throws Exception {
    Path vaultPath = tempDir.resolve("vault.enc");
    TestClock clock = new TestClock(Instant.parse("2026-01-01T00:00:00Z"));
    EncryptedSecretStore legacy = new EncryptedSecretStore(vaultPath, clock);
    legacy.unlock("master-password".toCharArray(), Duration.ofMinutes(5));
    legacy.put(CredentialId.random(), "super-secret".toCharArray());
    // Simulate a file written before verifiers existed.
    Files.writeString(vaultPath, Files.readString(vaultPath).replaceAll("(?s)\"verifier\" : \\{.*?},", ""));
    assertThat(Files.readString(vaultPath)).doesNotContain("verifier");

    EncryptedSecretStore restarted = new EncryptedSecretStore(vaultPath, clock);
    assertThatThrownBy(() -> restarted.unlock("wrong-password".toCharArray(), Duration.ofMinutes(5)))
        .isInstanceOf(CoreException.class);
    restarted.unlock("master-password".toCharArray(), Duration.ofMinutes(5));

    assertThat(Files.readString(vaultPath)).contains("verifier");
  }

  @Test
  void unlock_ofNewVault_acceptsThePasswordAndWritesAVerifier() throws Exception {
    Path vaultPath = tempDir.resolve("vault.enc");
    EncryptedSecretStore store = new EncryptedSecretStore(vaultPath, new TestClock(Instant.parse("2026-01-01T00:00:00Z")));

    store.unlock("chosen-master-password".toCharArray(), Duration.ofMinutes(5));

    assertThat(store.isUnlocked()).isTrue();
    assertThat(Files.readString(vaultPath)).contains("verifier").doesNotContain("liquibase-ui-vault-verifier");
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
