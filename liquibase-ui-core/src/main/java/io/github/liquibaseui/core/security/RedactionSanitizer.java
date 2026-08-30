package io.github.liquibaseui.core.security;

import java.util.Objects;
import java.util.regex.Pattern;

public final class RedactionSanitizer {

  private static final Pattern JDBC_USERINFO_PATTERN = Pattern.compile("(?i)(jdbc:[^\\s]+://)([^@/\\s]+)@");
  private static final Pattern SECRET_KV_PATTERN =
      Pattern.compile("(?i)(password|passwd|secret|token|api[_-]?key)\\s*[=:]\\s*[^\\s,;]+");

  private RedactionSanitizer() {
  }

  public static String redact(String input) {
    Objects.requireNonNull(input, "input is required");
    String redactedJdbc = JDBC_USERINFO_PATTERN.matcher(input).replaceAll("$1***@");
    return SECRET_KV_PATTERN.matcher(redactedJdbc).replaceAll("$1=***");
  }
}
