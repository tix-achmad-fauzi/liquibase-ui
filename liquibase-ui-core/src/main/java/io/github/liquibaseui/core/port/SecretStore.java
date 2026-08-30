package io.github.liquibaseui.core.port;

import io.github.liquibaseui.core.domain.project.CredentialId;
import java.time.Duration;
import java.util.Optional;

public interface SecretStore {

  void unlock(char[] masterPassword, Duration inactivityTimeout);

  void lock();

  boolean isUnlocked();

  void put(CredentialId credentialId, char[] secret);

  Optional<char[]> get(CredentialId credentialId);

  void delete(CredentialId credentialId);
}
