package io.github.liquibaseui.store.user;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class Argon2PasswordHasherTest {

  private static final String PASSWORD = "correct horse battery";

  private final Argon2PasswordHasher hasher = new Argon2PasswordHasher();

  @Test
  void hash_producesSaltedArgon2idEncodingThatNeverEqualsPlaintext() {
    String first = hasher.hash(PASSWORD.toCharArray());
    String second = hasher.hash(PASSWORD.toCharArray());

    assertThat(first).startsWith("$argon2id$").contains("m=19456,t=2,p=1").doesNotContain(PASSWORD);
    assertThat(first).isNotEqualTo(second);
  }

  @Test
  void verify_acceptsCorrectAndRejectsWrongPassword() {
    String hash = hasher.hash(PASSWORD.toCharArray());

    assertThat(hasher.verify(hash, PASSWORD.toCharArray())).isTrue();
    assertThat(hasher.verify(hash, "wrong horse battery".toCharArray())).isFalse();
  }

  @Test
  void hashAndVerify_wipeInputArrays() {
    char[] toHash = PASSWORD.toCharArray();
    String hash = hasher.hash(toHash);
    char[] toVerify = PASSWORD.toCharArray();

    hasher.verify(hash, toVerify);

    assertThat(toHash).containsOnly('\0');
    assertThat(toVerify).containsOnly('\0');
  }

  @Test
  void verify_whenHashMalformedOrNotArgon2id_returnsFalseAndWipes() {
    char[] password = PASSWORD.toCharArray();

    assertThat(hasher.verify(null, PASSWORD.toCharArray())).isFalse();
    assertThat(hasher.verify(PASSWORD, PASSWORD.toCharArray())).isFalse();
    assertThat(hasher.verify("$argon2id$garbage", password)).isFalse();
    assertThat(password).containsOnly('\0');
  }
}
