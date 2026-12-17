package io.github.liquibaseui.store.vault;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.liquibaseui.core.domain.project.CredentialId;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.core.port.SecretStore;
import de.mkammerer.argon2.Argon2Advanced;
import de.mkammerer.argon2.Argon2Factory;
import de.mkammerer.argon2.Argon2Factory.Argon2Types;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Server-wide vault: secrets encrypted with AES-GCM under a key derived from the master password
 * (Argon2id), persisted to one owner-only file.
 *
 * <p>Wrong master password (docs/v7/TECH.md §6.2): the file carries a verifier, a known value
 * encrypted with the vault key. {@link #unlock} derives the key and decrypts the verifier (or, for a
 * file written before verifiers existed, an existing entry) before changing any state; on failure it
 * throws {@code CoreException(VAULT_PASSWORD_INVALID)} and the vault stays as it was. A vault without
 * a verifier gets one at its first successful unlock.
 */
public class EncryptedSecretStore implements SecretStore {

  private static final int ARGON2_ITERATIONS = 4;
  private static final int ARGON2_MEMORY_KIB = 65_536;
  private static final int ARGON2_PARALLELISM = 1;
  private static final int KEY_SIZE_BYTES = 32;
  private static final int NONCE_SIZE_BYTES = 12;
  private static final int GCM_TAG_BITS = 128;
  private static final byte[] VERIFIER_PLAINTEXT = "liquibase-ui-vault-verifier-v1".getBytes(StandardCharsets.UTF_8);

  private final ObjectMapper objectMapper;
  private final Path vaultFile;
  private final Clock clock;
  private final SecureRandom secureRandom;
  private final Argon2Advanced argon2;

  private SecretKeySpec derivedKey;
  private byte[] salt;
  private EncryptedEntry verifier;
  private Instant lastAccessAt;
  private Duration inactivityTimeout = Duration.ofMinutes(15);
  private final Map<UUID, EncryptedEntry> entries = new HashMap<>();

  public EncryptedSecretStore() {
    this(defaultVaultPath(), Clock.systemUTC());
  }

  public EncryptedSecretStore(Path vaultFile, Clock clock) {
    this.objectMapper = new ObjectMapper();
    this.vaultFile = Objects.requireNonNull(vaultFile, "vaultFile is required");
    this.clock = Objects.requireNonNull(clock, "clock is required");
    this.secureRandom = new SecureRandom();
    this.argon2 = Argon2Factory.createAdvanced(Argon2Types.ARGON2id);
  }

  @Override
  public synchronized void unlock(char[] masterPassword, Duration inactivityTimeout) {
    Objects.requireNonNull(masterPassword, "masterPassword is required");
    try {
      Objects.requireNonNull(inactivityTimeout, "inactivityTimeout is required");
      if (inactivityTimeout.isNegative() || inactivityTimeout.isZero()) {
        throw new IllegalArgumentException("inactivityTimeout must be > 0");
      }

      VaultDocument existing = readDocument();
      byte[] candidateSalt = existing != null ? decode(existing.salt) : randomBytes(16);
      Map<UUID, EncryptedEntry> candidateEntries = existing != null && existing.entries != null
          ? parseEntries(existing.entries)
          : Map.of();
      EncryptedEntry candidateVerifier = existing == null ? null : existing.verifier;

      byte[] rawKey = argon2.rawHash(ARGON2_ITERATIONS, ARGON2_MEMORY_KIB, ARGON2_PARALLELISM, masterPassword,
          candidateSalt);
      SecretKeySpec candidateKey = new SecretKeySpec(rawKey, 0, KEY_SIZE_BYTES, "AES");
      requireKeyMatches(candidateKey, candidateVerifier, candidateEntries);

      this.salt = candidateSalt;
      this.entries.clear();
      this.entries.putAll(candidateEntries);
      this.derivedKey = candidateKey;
      this.lastAccessAt = clock.instant();
      this.inactivityTimeout = inactivityTimeout;
      this.verifier = candidateVerifier != null ? candidateVerifier : newVerifier();
      persist();
    } finally {
      argon2.wipeArray(masterPassword);
    }
  }

  /**
   * Decrypts the verifier, or any existing entry when the file has no verifier yet, with the
   * candidate key. A new vault (nothing encrypted yet) accepts any password.
   */
  private static void requireKeyMatches(
      SecretKeySpec candidateKey,
      EncryptedEntry candidateVerifier,
      Map<UUID, EncryptedEntry> candidateEntries
  ) {
    EncryptedEntry probe = candidateVerifier != null
        ? candidateVerifier
        : candidateEntries.values().stream().findFirst().orElse(null);
    if (probe == null) {
      return;
    }
    try {
      byte[] plaintext = decrypt(candidateKey, decode(probe.ciphertext), decode(probe.nonce));
      if (candidateVerifier != null && !Arrays.equals(plaintext, VERIFIER_PLAINTEXT)) {
        throw new GeneralSecurityException("verifier mismatch");
      }
    } catch (GeneralSecurityException | IllegalArgumentException exception) {
      throw new CoreException(ErrorCode.VAULT_PASSWORD_INVALID, "The vault master password is incorrect");
    }
  }

  private EncryptedEntry newVerifier() {
    byte[] nonce = randomBytes(NONCE_SIZE_BYTES);
    return new EncryptedEntry(encode(nonce), encode(encrypt(VERIFIER_PLAINTEXT.clone(), nonce)));
  }

  @Override
  public synchronized void lock() {
    this.derivedKey = null;
    this.lastAccessAt = null;
  }

  @Override
  public synchronized boolean isUnlocked() {
    autoLockIfExpired();
    return derivedKey != null;
  }

  @Override
  public synchronized void put(CredentialId credentialId, char[] secret) {
    requireUnlocked();
    Objects.requireNonNull(credentialId, "credentialId is required");
    Objects.requireNonNull(secret, "secret is required");
    try {
      byte[] nonce = randomBytes(NONCE_SIZE_BYTES);
      byte[] plaintext = new String(secret).getBytes(StandardCharsets.UTF_8);
      byte[] ciphertext = encrypt(plaintext, nonce);
      entries.put(credentialId.value(), new EncryptedEntry(encode(nonce), encode(ciphertext)));
      persist();
    } finally {
      argon2.wipeArray(secret);
    }
  }

  @Override
  public synchronized Optional<char[]> get(CredentialId credentialId) {
    requireUnlocked();
    Objects.requireNonNull(credentialId, "credentialId is required");
    EncryptedEntry entry = entries.get(credentialId.value());
    if (entry == null) {
      return Optional.empty();
    }

    try {
      byte[] plaintext = decrypt(decode(entry.ciphertext), decode(entry.nonce));
      return Optional.of(new String(plaintext, StandardCharsets.UTF_8).toCharArray());
    } catch (GeneralSecurityException | IllegalArgumentException exception) {
      throw new IllegalStateException("Stored secret could not be decrypted", exception);
    }
  }

  @Override
  public synchronized void delete(CredentialId credentialId) {
    requireUnlocked();
    Objects.requireNonNull(credentialId, "credentialId is required");
    entries.remove(credentialId.value());
    persist();
  }

  private void requireUnlocked() {
    autoLockIfExpired();
    if (derivedKey == null) {
      throw new IllegalStateException("Vault is locked");
    }
    lastAccessAt = clock.instant();
  }

  private void autoLockIfExpired() {
    if (derivedKey == null || lastAccessAt == null) {
      return;
    }
    Instant expiresAt = lastAccessAt.plus(inactivityTimeout);
    if (!clock.instant().isBefore(expiresAt)) {
      lock();
    }
  }

  private byte[] encrypt(byte[] plaintext, byte[] nonce) {
    try {
      Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
      cipher.init(Cipher.ENCRYPT_MODE, derivedKey, new GCMParameterSpec(GCM_TAG_BITS, nonce));
      return cipher.doFinal(plaintext);
    } catch (GeneralSecurityException exception) {
      throw new IllegalStateException("Failed to encrypt secret", exception);
    }
  }

  private byte[] decrypt(byte[] ciphertext, byte[] nonce) throws GeneralSecurityException {
    return decrypt(derivedKey, ciphertext, nonce);
  }

  private static byte[] decrypt(SecretKeySpec key, byte[] ciphertext, byte[] nonce) throws GeneralSecurityException {
    Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
    cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_BITS, nonce));
    return cipher.doFinal(ciphertext);
  }

  private void persist() {
    try {
      Files.createDirectories(vaultFile.getParent());

      VaultDocument document = new VaultDocument();
      document.version = 1;
      document.salt = encode(salt);
      document.verifier = verifier;
      document.entries = new HashMap<>();
      for (Map.Entry<UUID, EncryptedEntry> entry : entries.entrySet()) {
        document.entries.put(entry.getKey().toString(), entry.getValue());
      }

      objectMapper.writerWithDefaultPrettyPrinter().writeValue(vaultFile.toFile(), document);
      applyOwnerOnlyPermissions(vaultFile);
    } catch (IOException exception) {
      throw new IllegalStateException("Failed to persist vault", exception);
    }
  }

  private VaultDocument readDocument() {
    if (!Files.exists(vaultFile)) {
      return null;
    }
    try {
      return objectMapper.readValue(vaultFile.toFile(), VaultDocument.class);
    } catch (IOException exception) {
      throw new IllegalStateException("Failed to read vault", exception);
    }
  }

  private static Map<UUID, EncryptedEntry> parseEntries(Map<String, EncryptedEntry> values) {
    Map<UUID, EncryptedEntry> parsed = new HashMap<>();
    for (Map.Entry<String, EncryptedEntry> entry : values.entrySet()) {
      parsed.put(UUID.fromString(entry.getKey()), entry.getValue());
    }
    return parsed;
  }

  private byte[] randomBytes(int size) {
    byte[] random = new byte[size];
    secureRandom.nextBytes(random);
    return random;
  }

  private static String encode(byte[] bytes) {
    return Base64.getEncoder().encodeToString(bytes);
  }

  private static byte[] decode(String value) {
    return Base64.getDecoder().decode(value);
  }

  private static Path defaultVaultPath() {
    return Path.of(System.getProperty("user.home"), ".liquibase-ui", "vault.enc");
  }

  private static void applyOwnerOnlyPermissions(Path file) {
    try {
      Set<PosixFilePermission> permissions = EnumSet.of(
          PosixFilePermission.OWNER_READ,
          PosixFilePermission.OWNER_WRITE
      );
      Files.setPosixFilePermissions(file, permissions);
    } catch (UnsupportedOperationException | IOException ignored) {
      // No-op for non-POSIX file systems.
    }
  }

  static final class VaultDocument {
    public int version;
    public String salt;
    public EncryptedEntry verifier;
    public Map<String, EncryptedEntry> entries;
  }

  static final class EncryptedEntry {
    public String nonce;
    public String ciphertext;

    public EncryptedEntry() {
    }

    EncryptedEntry(String nonce, String ciphertext) {
      this.nonce = nonce;
      this.ciphertext = ciphertext;
    }
  }
}
