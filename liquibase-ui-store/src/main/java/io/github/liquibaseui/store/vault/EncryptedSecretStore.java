package io.github.liquibaseui.store.vault;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.liquibaseui.core.domain.project.CredentialId;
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

public class EncryptedSecretStore implements SecretStore {

  private static final int ARGON2_ITERATIONS = 4;
  private static final int ARGON2_MEMORY_KIB = 65_536;
  private static final int ARGON2_PARALLELISM = 1;
  private static final int KEY_SIZE_BYTES = 32;
  private static final int NONCE_SIZE_BYTES = 12;
  private static final int GCM_TAG_BITS = 128;

  private final ObjectMapper objectMapper;
  private final Path vaultFile;
  private final Clock clock;
  private final SecureRandom secureRandom;
  private final Argon2Advanced argon2;

  private SecretKeySpec derivedKey;
  private byte[] salt;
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
    this.inactivityTimeout = Objects.requireNonNull(inactivityTimeout, "inactivityTimeout is required");
    if (inactivityTimeout.isNegative() || inactivityTimeout.isZero()) {
      throw new IllegalArgumentException("inactivityTimeout must be > 0");
    }

    VaultDocument existing = readDocument();
    if (existing != null) {
      this.salt = decode(existing.salt);
      this.entries.clear();
      this.entries.putAll(existing.entries == null ? Map.of() : parseEntries(existing.entries));
    } else {
      this.salt = randomBytes(16);
      this.entries.clear();
    }

    byte[] rawKey = argon2.rawHash(ARGON2_ITERATIONS, ARGON2_MEMORY_KIB, ARGON2_PARALLELISM, masterPassword, salt);
    this.derivedKey = new SecretKeySpec(rawKey, 0, KEY_SIZE_BYTES, "AES");
    this.lastAccessAt = clock.instant();
    argon2.wipeArray(masterPassword);
    persist();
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
    Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
    cipher.init(Cipher.DECRYPT_MODE, derivedKey, new GCMParameterSpec(GCM_TAG_BITS, nonce));
    return cipher.doFinal(ciphertext);
  }

  private void persist() {
    try {
      Files.createDirectories(vaultFile.getParent());

      VaultDocument document = new VaultDocument();
      document.version = 1;
      document.salt = encode(salt);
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
