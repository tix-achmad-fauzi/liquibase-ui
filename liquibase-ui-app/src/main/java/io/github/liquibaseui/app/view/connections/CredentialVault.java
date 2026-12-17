package io.github.liquibaseui.app.view.connections;

import io.github.liquibaseui.core.domain.project.CredentialId;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.core.port.SecretStore;
import java.util.Arrays;
import java.util.Objects;

/**
 * Connection passwords in the shared vault (docs/v7/TECH.md §6, AC7). A password typed into the form
 * goes straight to {@link SecretStore#put} under the connection's {@code credentialRef}; the project
 * file keeps only that reference. A locked vault is the typed {@code VAULT_LOCKED} error. Every
 * {@code char[]} handed in is wiped.
 *
 * <p>Uses the core {@link SecretStore} port directly: {@code ConnectionService} has a read use case
 * ({@code resolveCredential}) but none for storing a credential.
 */
final class CredentialVault {

  private final SecretStore secretStore;

  CredentialVault(SecretStore secretStore) {
    this.secretStore = Objects.requireNonNull(secretStore, "secretStore is required");
  }

  /** Stores {@code secret} under {@code credentialRef}, then wipes it. */
  void store(CredentialId credentialRef, char[] secret) {
    Objects.requireNonNull(credentialRef, "credentialRef is required");
    try {
      requireUnlocked();
      secretStore.put(credentialRef, secret);
    } catch (IllegalStateException lockedMeanwhile) {
      throw secretStore.isUnlocked() ? lockedMeanwhile : vaultLocked();
    } finally {
      Arrays.fill(secret, '\0');
    }
  }

  /** The stored password, or an empty one when none was entered yet. The caller wipes it. */
  char[] secretFor(CredentialId credentialRef) {
    Objects.requireNonNull(credentialRef, "credentialRef is required");
    requireUnlocked();
    return secretStore.get(credentialRef).orElseGet(() -> new char[0]);
  }

  private void requireUnlocked() {
    if (!secretStore.isUnlocked()) {
      throw vaultLocked();
    }
  }

  private static CoreException vaultLocked() {
    return new CoreException(ErrorCode.VAULT_LOCKED, "The vault is locked; an ADMIN must unlock it");
  }
}
