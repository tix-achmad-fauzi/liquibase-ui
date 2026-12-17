package io.github.liquibaseui.app.service;

import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Adds one include to the text of a master changelog (docs/v11/PLAN.md, Assumptions 7-8).
 *
 * <p>Editing is textual, not a re-serialisation, so comments, formatting and the line separator of
 * the master survive. Only the shapes written by the v10 scaffold (and plain variants of them) are
 * recognised; anything else throws {@code CHANGELOG_MASTER_UNSUPPORTED} instead of being guessed.
 * Pure text: no I/O. The caller re-parses the result with Liquibase.
 */
public interface MasterChangelogEditor {

  /**
   * @param masterText   the current master text
   * @param relativeFile the file to include, relative to the master (for example {@code changesets/a.yaml})
   * @return the master text with the include appended as the last entry
   * @throws CoreException {@code CHANGELOG_MASTER_UNSUPPORTED} when the shape is not recognised
   */
  String withInclude(String masterText, String relativeFile);

  /**
   * The editor for a master by its file extension: YAML ({@code .yaml}, {@code .yml}) or XML.
   *
   * @throws CoreException {@code CHANGELOG_MASTER_UNSUPPORTED} for any other extension
   */
  static MasterChangelogEditor forMaster(Path master) {
    Objects.requireNonNull(master, "master is required");
    String name = master.getFileName() == null ? "" : master.getFileName().toString().toLowerCase(Locale.ROOT);
    if (name.endsWith(".yaml") || name.endsWith(".yml")) {
      return new Yaml();
    }
    if (name.endsWith(".xml")) {
      return new Xml();
    }
    throw unsupported("Only XML and YAML master changelogs can be edited: " + name);
  }

  private static CoreException unsupported(String message) {
    return new CoreException(ErrorCode.CHANGELOG_MASTER_UNSUPPORTED, message);
  }

  private static String requireFile(String masterText, String relativeFile) {
    Objects.requireNonNull(masterText, "masterText is required");
    Objects.requireNonNull(relativeFile, "relativeFile is required");
    if (relativeFile.isBlank() || relativeFile.indexOf('\n') >= 0 || relativeFile.indexOf('\r') >= 0) {
      throw new IllegalArgumentException("relativeFile must be a single non-blank line");
    }
    return relativeFile;
  }

  private static String separator(String text) {
    return text.contains("\r\n") ? "\r\n" : "\n";
  }

  /** YAML master: {@code databaseChangeLog: []} or a block list that is the last top-level key. */
  final class Yaml implements MasterChangelogEditor {

    private static final int DEFAULT_INDENT = 2;
    private static final int CHILD_INDENT = 4;

    private static final Pattern KEY = Pattern.compile("^databaseChangeLog[ \\t]*:", Pattern.MULTILINE);
    private static final Pattern KEY_LINE = Pattern.compile(
        "^databaseChangeLog:[ \\t]*(\\[[ \\t]*\\])?[ \\t]*(#[^\\r\\n]*)?$", Pattern.MULTILINE);
    private static final Pattern PLAIN = Pattern.compile("[A-Za-z0-9._/-]+");

    @Override
    public String withInclude(String masterText, String relativeFile) {
      requireFile(masterText, relativeFile);
      String separator = separator(masterText);
      Matcher key = KEY.matcher(masterText);
      if (!key.find() || key.find()) {
        throw unsupported("The master must contain exactly one top-level databaseChangeLog key");
      }
      Matcher line = KEY_LINE.matcher(masterText);
      if (!line.find()) {
        throw unsupported("databaseChangeLog must be an empty list or a block list");
      }
      if (line.group(1) != null) {
        return replaceEmptyList(masterText, line, relativeFile, separator);
      }
      int indent = listIndent(masterText.substring(line.end()));
      String tail = masterText.endsWith("\n") ? "" : separator;
      return masterText + tail + item(indent, relativeFile, separator) + separator;
    }

    /** {@code databaseChangeLog: []} becomes a block list; a comment on that line is kept. */
    private static String replaceEmptyList(String text, Matcher line, String file, String separator) {
      String comment = line.group(2) == null ? "" : " " + line.group(2);
      return text.substring(0, line.start())
          + "databaseChangeLog:" + comment + separator
          + item(DEFAULT_INDENT, file, separator)
          + text.substring(line.end());
    }

    /**
     * Indent of the existing list items. The key must be the last top-level key: a later line at
     * column 0 may only be another item of a column-0 list.
     */
    private static int listIndent(String rest) {
      int indent = -1;
      for (String line : rest.split("\\R", -1)) {
        String content = line.strip();
        if (content.isEmpty() || content.startsWith("#")) {
          continue;
        }
        int spaces = 0;
        while (spaces < line.length() && line.charAt(spaces) == ' ') {
          spaces++;
        }
        if (spaces < line.length() && Character.isWhitespace(line.charAt(spaces))) {
          throw unsupported("Tabs are not supported in the master's indentation");
        }
        boolean dash = line.startsWith("-", spaces) && (line.length() == spaces + 1 || line.charAt(spaces + 1) == ' ');
        if (indent < 0) {
          if (!dash) {
            throw unsupported("databaseChangeLog must be followed by a list of entries");
          }
          indent = spaces;
        } else if (spaces == 0 && !dash) {
          throw unsupported("databaseChangeLog must be the last top-level key of the master");
        }
      }
      if (indent < 0) {
        throw unsupported("databaseChangeLog has no entries to append to");
      }
      return indent;
    }

    private static String item(int indent, String file, String separator) {
      String pad = " ".repeat(indent);
      String child = " ".repeat(indent + CHILD_INDENT);
      return pad + "- include:" + separator
          + child + "file: " + scalar(file) + separator
          + child + "relativeToChangelogFile: true";
    }

    private static String scalar(String value) {
      if (PLAIN.matcher(value).matches()) {
        return value;
      }
      return '"' + value.replace("\\", "\\\\").replace("\"", "\\\"") + '"';
    }
  }

  /** XML master: the include goes before the last {@code </databaseChangeLog>}. */
  final class Xml implements MasterChangelogEditor {

    private static final String CLOSE = "</databaseChangeLog>";
    private static final String INDENT = "    ";

    @Override
    public String withInclude(String masterText, String relativeFile) {
      requireFile(masterText, relativeFile);
      int close = masterText.lastIndexOf(CLOSE);
      if (close < 0 || insideComment(masterText, close)) {
        throw unsupported("The master has no closing </databaseChangeLog> tag");
      }
      String separator = separator(masterText);
      String include = INDENT + "<include file=\"" + escaped(relativeFile)
          + "\" relativeToChangelogFile=\"true\"/>";
      int lineStart = masterText.lastIndexOf('\n', close - 1) + 1;
      boolean ownLine = masterText.substring(lineStart, close).isBlank();
      String insertion = ownLine ? include + separator : separator + include + separator;
      int position = ownLine ? lineStart : close;
      return masterText.substring(0, position) + insertion + masterText.substring(position);
    }

    private static boolean insideComment(String text, int index) {
      int open = text.lastIndexOf("<!--", index);
      return open >= 0 && (text.indexOf("-->", open) < 0 || text.indexOf("-->", open) >= index);
    }

    private static String escaped(String value) {
      return value
          .replace("&", "&amp;")
          .replace("<", "&lt;")
          .replace(">", "&gt;")
          .replace("\"", "&quot;");
    }
  }
}
