package io.github.liquibaseui.app.view.firstlaunch;

import static org.assertj.core.api.Assertions.assertThat;

import com.vaadin.browserless.SpringBrowserlessTest;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.ListItem;
import com.vaadin.flow.component.html.UnorderedList;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.TextField;
import io.github.liquibaseui.app.TestServerDirectories;
import io.github.liquibaseui.app.bootstrap.LiquibaseUiApplication;
import io.github.liquibaseui.core.domain.project.ChangelogFormat;
import io.github.liquibaseui.core.domain.project.ProjectScaffold;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** docs/v10 AC2-AC4: four mandatory fields, a live file list, and no Create while anything is invalid. */
@SpringBootTest(classes = LiquibaseUiApplication.class)
@WithMockUser(username = "olivia", roles = "ADMIN")
class NewProjectDialogTest extends SpringBrowserlessTest {

  private static final TestServerDirectories DIRECTORIES = TestServerDirectories.create("lbui-new-project-dialog");

  private final List<ProjectScaffold> created = new ArrayList<>();
  private NewProjectDialog dialog;

  @DynamicPropertySource
  static void serverDirectories(DynamicPropertyRegistry registry) {
    DIRECTORIES.register(registry);
  }

  @BeforeEach
  void openDialog() {
    created.clear();
    dialog = new NewProjectDialog("olivia", created::add);
    dialog.open();
    roundTrip();
  }

  @Test
  void fields_areRequiredAndPrefilled() {
    assertThat($(Dialog.class).id("new-project-dialog").isOpened()).isTrue();
    assertThat(dialog.name.getValue()).isEmpty();
    assertThat(dialog.database.getValue()).isEqualTo("main");
    assertThat(dialog.author.getValue()).isEqualTo("olivia");
    assertThat(dialog.format.getValue()).isEqualTo(ChangelogFormat.YAML);
    assertThat(dialog.format.isEmptySelectionAllowed()).isFalse();
    assertThat($(TextField.class).id("new-project-name")).isSameAs(dialog.name);
    assertThat($(TextField.class).id("new-project-database")).isSameAs(dialog.database);
    assertThat($(TextField.class).id("new-project-author")).isSameAs(dialog.author);
    assertThat($(Select.class).id("new-project-format")).isSameAs(dialog.format);
  }

  @Test
  void create_isDisabledUntilTheNameIsValid() {
    assertThat(dialog.create.isEnabled()).isFalse();

    test(dialog.name).setValue("demo");

    assertThat(dialog.name.isInvalid()).isFalse();
    assertThat(dialog.create.isEnabled()).isTrue();
  }

  @Test
  void clearingAnyField_disablesCreateAndShowsItsError() {
    test(dialog.name).setValue("demo");

    test(dialog.name).setValue("");
    assertThat(dialog.name.isInvalid()).isTrue();
    assertThat(dialog.name.getErrorMessage()).isEqualTo("Enter a directory name.");
    assertThat(dialog.create.isEnabled()).isFalse();
    test(dialog.name).setValue("demo");
    assertThat(dialog.create.isEnabled()).isTrue();

    test(dialog.database).setValue("");
    assertThat(dialog.database.isInvalid()).isTrue();
    assertThat(dialog.database.getErrorMessage()).isEqualTo("Enter a logical database name.");
    assertThat(dialog.create.isEnabled()).isFalse();
    test(dialog.database).setValue("orders");
    assertThat(dialog.create.isEnabled()).isTrue();

    test(dialog.author).setValue("");
    assertThat(dialog.author.isInvalid()).isTrue();
    assertThat(dialog.author.getErrorMessage()).isEqualTo("Enter a changeset author.");
    assertThat(dialog.create.isEnabled()).isFalse();
  }

  @ParameterizedTest
  @ValueSource(strings = {"..", "a/b", "a\\b", ".hidden", "C:", "-x", "has space", " demo"})
  void invalidDirectoryNames_areRefused(String value) {
    test(dialog.name).setValue(value);

    assertThat(dialog.name.isInvalid()).as(value).isTrue();
    assertThat(dialog.name.getErrorMessage()).startsWith("Start with a letter or digit");
    assertThat(dialog.create.isEnabled()).isFalse();
  }

  @Test
  void directoryNameOf65Characters_isRefusedAndOf64IsAccepted() {
    test(dialog.name).setValue("a".repeat(65));
    assertThat(dialog.name.isInvalid()).isTrue();
    assertThat(dialog.create.isEnabled()).isFalse();

    test(dialog.name).setValue("a".repeat(64));
    assertThat(dialog.name.isInvalid()).isFalse();
    assertThat(dialog.create.isEnabled()).isTrue();
  }

  @Test
  void invalidAuthorAndDatabase_areRefused() {
    test(dialog.name).setValue("demo");

    test(dialog.author).setValue("a:b");
    assertThat(dialog.author.isInvalid()).isTrue();
    assertThat(dialog.create.isEnabled()).isFalse();
    test(dialog.author).setValue("a\nb");
    assertThat(dialog.author.isInvalid()).isTrue();
    test(dialog.author).setValue("a".repeat(65));
    assertThat(dialog.author.isInvalid()).isTrue();
    test(dialog.author).setValue("   ");
    assertThat(dialog.author.isInvalid()).isTrue();
    test(dialog.author).setValue("olivia");
    assertThat(dialog.create.isEnabled()).isTrue();

    test(dialog.database).setValue("d".repeat(101));
    assertThat(dialog.database.isInvalid()).isTrue();
    assertThat(dialog.database.getErrorMessage()).isEqualTo("Use 1 to 100 characters.");
    assertThat(dialog.create.isEnabled()).isFalse();
    test(dialog.database).setValue("   ");
    assertThat(dialog.database.isInvalid()).isTrue();
    test(dialog.database).setValue("d".repeat(100));
    assertThat(dialog.create.isEnabled()).isTrue();
  }

  @Test
  void fileList_showsTheFivePathsAndFollowsNameAndFormat() {
    assertThat(fileList()).containsExactly(
        "<name>/liquibase-ui.yaml",
        "<name>/ddl/db.changelog-master.yaml",
        "<name>/ddl/changesets/0001-example.yaml",
        "<name>/dml/db.changelog-master.yaml",
        "<name>/dml/changesets/0001-example.yaml");

    test(dialog.name).setValue("demo");
    test(dialog.format).selectItem("XML");
    assertThat(fileList()).containsExactly(
        "demo/liquibase-ui.yaml",
        "demo/ddl/db.changelog-master.xml",
        "demo/ddl/changesets/0001-example.xml",
        "demo/dml/db.changelog-master.xml",
        "demo/dml/changesets/0001-example.xml");

    test(dialog.format).selectItem("SQL (formatted SQL examples, YAML masters)");
    assertThat(fileList()).contains(
        "demo/ddl/db.changelog-master.yaml",
        "demo/ddl/changesets/0001-example.sql",
        "demo/dml/changesets/0001-example.sql");
    assertThat($(UnorderedList.class).id("new-project-files")).isSameAs(dialog.files);
  }

  @Test
  void create_handsTheScaffoldToTheCallbackAndStaysOpen() {
    test(dialog.name).setValue("demo");
    test(dialog.database).setValue("  orders ");
    test(dialog.format).selectItem("XML");

    test($(Button.class).id("new-project-create")).click();

    assertThat(created).containsExactly(new ProjectScaffold("demo", "orders", "olivia", ChangelogFormat.XML));
    assertThat(dialog.isOpened()).isTrue();
  }

  @Test
  void cancel_closesWithoutCallingBack() {
    test(dialog.name).setValue("demo");

    test($(Button.class).id("new-project-cancel")).click();

    assertThat(dialog.isOpened()).isFalse();
    assertThat(created).isEmpty();
  }

  @Test
  void showNameError_marksTheNameFieldInvalid() {
    test(dialog.name).setValue("demo");

    dialog.showNameError("A folder with this name already exists in the workspace. Choose another name.");

    assertThat(dialog.name.isInvalid()).isTrue();
    assertThat(dialog.name.getErrorMessage()).startsWith("A folder with this name already exists");
  }

  private List<String> fileList() {
    return dialog.files.getChildren().map(child -> ((ListItem) child).getText()).toList();
  }
}
