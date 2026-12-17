package io.github.liquibaseui.app.service;

import java.text.Normalizer;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Builds changeset ids of the form {@code <YYYYMMDDHH>-<sequence>-<title>} (docs/v11/PLAN.md D6-D8,
 * Assumptions 4-5), for example {@code 2026121614-0003-add-orders-table}. Pure logic, no I/O.
 *
 * <p>The hour is rendered in the zone given at construction (the server's zone by default). The
 * sequence is global per stream: the highest one already used plus one.
 */
class ChangesetIdGenerator {

  private static final int MAX_SLUG_LENGTH = 50;
  private static final Pattern NON_SLUG = Pattern.compile("[^a-z0-9]+");
  private static final Pattern COMBINING_MARKS = Pattern.compile("\\p{M}+");
  private static final Pattern GENERATED = Pattern.compile("^\\d{10}-(\\d{4,})-");
  private static final DateTimeFormatter HOUR = DateTimeFormatter.ofPattern("yyyyMMddHH", Locale.ROOT);

  private final ZoneId zone;

  /** Uses the server's time zone. */
  ChangesetIdGenerator() {
    this(ZoneId.systemDefault());
  }

  ChangesetIdGenerator(ZoneId zone) {
    this.zone = Objects.requireNonNull(zone, "zone is required");
  }

  /**
   * The title as a lowercase, dash-separated slug of at most 50 characters ({@code Add Orders Table!}
   * becomes {@code add-orders-table}); accents are stripped. Empty when nothing usable is left.
   */
  static Optional<String> slug(String title) {
    Objects.requireNonNull(title, "title is required");
    String ascii = COMBINING_MARKS.matcher(Normalizer.normalize(title, Normalizer.Form.NFD)).replaceAll("");
    String slug = NON_SLUG.matcher(ascii.toLowerCase(Locale.ROOT)).replaceAll("-");
    slug = trimDashes(slug);
    if (slug.length() > MAX_SLUG_LENGTH) {
      slug = trimDashes(slug.substring(0, MAX_SLUG_LENGTH));
    }
    return slug.isEmpty() ? Optional.empty() : Optional.of(slug);
  }

  /**
   * The next sequence of a stream: the highest one found in {@code existingIds} or in
   * {@code existingFileNames} (names matching {@code ^\d{10}-(\d{4,})-}) plus one; 1 when none match.
   * Anything that does not follow the pattern, such as older hand-written ids, is ignored.
   */
  static long nextSequence(Collection<String> existingIds, Collection<String> existingFileNames) {
    Objects.requireNonNull(existingIds, "existingIds is required");
    Objects.requireNonNull(existingFileNames, "existingFileNames is required");
    long highest = 0;
    for (String value : existingIds) {
      highest = Math.max(highest, sequenceOf(value));
    }
    for (String value : existingFileNames) {
      highest = Math.max(highest, sequenceOf(value));
    }
    return highest + 1;
  }

  /** {@code <YYYYMMDDHH>-<sequence>-<slug>}; the sequence is zero-padded to 4 digits and grows after 9999. */
  String id(Instant now, long sequence, String slug) {
    Objects.requireNonNull(now, "now is required");
    Objects.requireNonNull(slug, "slug is required");
    if (sequence < 1) {
      throw new IllegalArgumentException("sequence must be positive");
    }
    if (slug.isBlank()) {
      throw new IllegalArgumentException("slug must not be blank");
    }
    return "%s-%04d-%s".formatted(HOUR.format(now.atZone(zone)), sequence, slug);
  }

  private static long sequenceOf(String value) {
    if (value == null) {
      return 0;
    }
    Matcher matcher = GENERATED.matcher(value);
    if (!matcher.find()) {
      return 0;
    }
    try {
      return Long.parseLong(matcher.group(1));
    } catch (NumberFormatException exception) {
      // More digits than a long holds: not an id this generator wrote.
      return 0;
    }
  }

  private static String trimDashes(String value) {
    int start = 0;
    int end = value.length();
    while (start < end && value.charAt(start) == '-') {
      start++;
    }
    while (end > start && value.charAt(end - 1) == '-') {
      end--;
    }
    return value.substring(start, end);
  }
}
