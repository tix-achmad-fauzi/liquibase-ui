package io.github.liquibaseui.cli;

import java.util.Objects;

public final class LiquibaseUiCliApplication {

  private LiquibaseUiCliApplication() {
  }

  public static void main(String[] args) {
    CliResponse response = run(args == null ? new String[0] : args);
    System.out.println(response.toJson());
    if (!response.success()) {
      System.exit(1);
    }
  }

  static CliResponse run(String[] args) {
    Objects.requireNonNull(args, "args are required");
    if (args.length == 0) {
      return CliResponse.failure("usage", "USAGE_ERROR", "Expected one command: status|preview|promote");
    }
    String command = args[0].trim().toLowerCase();
    return switch (command) {
      case "status" -> CliResponse.success(command, "DEPLOYED", "Current promotion state is DEPLOYED");
      case "preview" -> CliResponse.success(command, "PENDING", "Preview generated successfully");
      case "promote" -> CliResponse.success(command, "BLOCKED_BY_GATE", "Promotion is blocked by gate");
      default -> CliResponse.failure(command, "UNKNOWN_COMMAND", "Unknown command: " + args[0]);
    };
  }

  record CliResponse(boolean success, String command, String state, String message) {

    static CliResponse success(String command, String state, String message) {
      return new CliResponse(true, command, state, message);
    }

    static CliResponse failure(String command, String state, String message) {
      return new CliResponse(false, command, state, message);
    }

    String toJson() {
      return "{\"success\":" + success
          + ",\"command\":\"" + escaped(command) + "\""
          + ",\"state\":\"" + escaped(state) + "\""
          + ",\"message\":\"" + escaped(message) + "\"}";
    }

    private static String escaped(String value) {
      return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
  }
}
