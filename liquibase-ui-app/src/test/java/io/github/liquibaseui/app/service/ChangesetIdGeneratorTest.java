package io.github.liquibaseui.app.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class ChangesetIdGeneratorTest {

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = {
      "Add Orders Table!|add-orders-table",
      "Add orders table|add-orders-table",
      "ÄÖ café|ao-cafe",
      "  --Create__orders--  |create-orders",
      "a   b---c|a-b-c",
      "v2 Rollout 2026|v2-rollout-2026"
  })
  void slug_whenTitleHasUsableCharacters_isLowercaseAndDashSeparated(String title, String expected) {
    assertEquals(Optional.of(expected), ChangesetIdGenerator.slug(title));
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "   ", "!!!", "---", "日本語"})
  void slug_whenNothingUsableIsLeft_isEmpty(String title) {
    assertEquals(Optional.empty(), ChangesetIdGenerator.slug(title));
  }

  @Test
  void slug_whenTitleIsLong_isCutToFiftyCharactersWithoutATrailingDash() {
    String slug = ChangesetIdGenerator.slug("a".repeat(60)).orElseThrow();
    assertEquals(50, slug.length());

    // The cut lands right after a dash: 49 letters, a space, then more.
    String cutAtDash = ChangesetIdGenerator.slug("a".repeat(49) + " bbbb").orElseThrow();
    assertEquals("a".repeat(49), cutAtDash);
  }

  @Test
  void nextSequence_whenNothingExists_isOne() {
    assertEquals(1, ChangesetIdGenerator.nextSequence(List.of(), List.of()));
  }

  @Test
  void nextSequence_whenIdsAndFileNamesExist_isTheHighestPlusOne() {
    assertEquals(10, ChangesetIdGenerator.nextSequence(
        List.of("2026121510-0007-x", "2026121510-0003-y"), List.of("2026121609-0009-y.yaml")));
    assertEquals(8, ChangesetIdGenerator.nextSequence(List.of("2026121510-0007-x"), List.of()));
    assertEquals(4, ChangesetIdGenerator.nextSequence(List.of(), List.of("2026121510-0003-x.xml")));
  }

  @Test
  void nextSequence_whenValuesDoNotFollowThePattern_ignoresThem() {
    assertEquals(1, ChangesetIdGenerator.nextSequence(
        List.of("1", "v5-xml-1", "001", "2026121510-7-x", "202612151-0007-x", "2026121510-0007"),
        List.of("0001-example.yaml", "db.changelog-master.yaml", "notes.txt")));
  }

  @Test
  void nextSequence_whenSequenceHasMoreThanFourDigits_keepsCounting() {
    assertEquals(10000, ChangesetIdGenerator.nextSequence(List.of("2026121510-9999-x"), List.of()));
    assertEquals(10001, ChangesetIdGenerator.nextSequence(List.of("2026121510-10000-x"), List.of()));
  }

  @Test
  void nextSequence_whenSequenceOverflowsALong_ignoresIt() {
    assertEquals(3, ChangesetIdGenerator.nextSequence(
        List.of("2026121510-" + "9".repeat(30) + "-x", "2026121510-0002-y"), List.of()));
  }

  @Test
  void id_whenInstantIsGiven_usesTheHourInTheConfiguredZone() {
    ChangesetIdGenerator jakarta = new ChangesetIdGenerator(ZoneId.of("Asia/Jakarta"));
    Instant now = Instant.parse("2026-12-16T07:30:00Z");

    assertEquals("2026121614-0003-add-orders-table", jakarta.id(now, 3, "add-orders-table"));
    assertEquals("2026121607-0003-add-orders-table",
        new ChangesetIdGenerator(ZoneId.of("UTC")).id(now, 3, "add-orders-table"));
  }

  @Test
  void id_whenZoneMovesTheDate_rollsOverTheDay() {
    Instant now = Instant.parse("2026-12-31T20:00:00Z");

    assertEquals("2027010103-0001-x", new ChangesetIdGenerator(ZoneId.of("Asia/Jakarta")).id(now, 1, "x"));
  }

  @Test
  void id_whenSequenceIsLarge_growsPastFourDigits() {
    String id = new ChangesetIdGenerator(ZoneId.of("UTC")).id(Instant.parse("2026-12-16T07:30:00Z"), 12345, "x");

    assertEquals("2026121607-12345-x", id);
  }

  @Test
  void id_whenInputIsInvalid_isRejected() {
    ChangesetIdGenerator generator = new ChangesetIdGenerator(ZoneId.of("UTC"));
    Instant now = Instant.parse("2026-12-16T07:30:00Z");

    assertThrows(IllegalArgumentException.class, () -> generator.id(now, 0, "x"));
    assertThrows(IllegalArgumentException.class, () -> generator.id(now, 1, " "));
    assertThrows(NullPointerException.class, () -> generator.id(null, 1, "x"));
    assertTrue(new ChangesetIdGenerator().id(now, 1, "x").endsWith("-0001-x"));
  }
}
