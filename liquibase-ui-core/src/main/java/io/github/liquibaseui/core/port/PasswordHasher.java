package io.github.liquibaseui.core.port;

/**
 * One-way password hashing (Argon2id in the store adapter). Both methods wipe {@code password}
 * before returning, also on failure.
 */
public interface PasswordHasher {

  /** Returns an encoded hash that embeds algorithm parameters and salt. */
  String hash(char[] password);

  /** Constant-time verification of {@code password} against an encoded hash. */
  boolean verify(String encodedHash, char[] password);
}
