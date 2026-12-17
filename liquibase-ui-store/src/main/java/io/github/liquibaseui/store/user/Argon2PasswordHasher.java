package io.github.liquibaseui.store.user;

import de.mkammerer.argon2.Argon2;
import de.mkammerer.argon2.Argon2Factory;
import de.mkammerer.argon2.Argon2Factory.Argon2Types;
import io.github.liquibaseui.core.port.PasswordHasher;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

/**
 * Argon2id password hashing (docs/v7/TECH.md §5.5): OWASP baseline parameters, encoded PHC string
 * with embedded parameters and salt, constant-time verification by the Argon2 reference library.
 * Input arrays are wiped on every path. Hashes and passwords are never logged.
 */
public class Argon2PasswordHasher implements PasswordHasher {

  static final int ITERATIONS = 2;
  static final int MEMORY_KIB = 19_456;
  static final int PARALLELISM = 1;
  static final String ENCODED_PREFIX = "$argon2id$";

  private final Argon2 argon2;

  public Argon2PasswordHasher() {
    this.argon2 = Argon2Factory.create(Argon2Types.ARGON2id);
  }

  @Override
  public String hash(char[] password) {
    Objects.requireNonNull(password, "password is required");
    try {
      return argon2.hash(ITERATIONS, MEMORY_KIB, PARALLELISM, password, StandardCharsets.UTF_8);
    } finally {
      argon2.wipeArray(password);
    }
  }

  /** Returns false (never throws) for a malformed or non-Argon2id hash. */
  @Override
  public boolean verify(String encodedHash, char[] password) {
    Objects.requireNonNull(password, "password is required");
    try {
      if (encodedHash == null || !encodedHash.startsWith(ENCODED_PREFIX)) {
        return false;
      }
      return argon2.verify(encodedHash, password, StandardCharsets.UTF_8);
    } catch (RuntimeException malformedHash) {
      return false;
    } finally {
      argon2.wipeArray(password);
    }
  }
}
