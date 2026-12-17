package io.github.liquibaseui.app.view.settings;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.PasswordField;
import com.vaadin.flow.component.textfield.TextField;
import io.github.liquibaseui.core.domain.user.Role;
import java.util.Arrays;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Dialogs of the user management section: create a user, reset a password. Passwords are typed
 * twice, handed over as {@code char[]} (the core service wipes them) and the fields are cleared;
 * policy checks (length, not equal to the username) stay in {@code UserAccountService}.
 */
final class UserDialogs {

  /** A new user as entered in the dialog. */
  record NewUser(String username, char[] password, Role role) {
  }

  private UserDialogs() {
  }

  static void create(Component owner, Consumer<NewUser> onSubmit) {
    Dialog dialog = new Dialog();
    dialog.setId("user-create-dialog");
    dialog.setHeaderTitle(owner.getTranslation("settings.users.createTitle"));
    TextField username = new TextField(owner.getTranslation("settings.users.username"));
    username.setId("user-create-username");
    username.setHelperText(owner.getTranslation("setup.username.helper"));
    Select<Role> role = new Select<>();
    role.setId("user-create-role");
    role.setLabel(owner.getTranslation("settings.users.role"));
    role.setItems(Role.values());
    role.setItemLabelGenerator(value -> owner.getTranslation("settings.role." + value.name()));
    role.setValue(Role.OPERATOR);
    PasswordFields passwords = new PasswordFields(owner, "user-create");
    Button save = new Button(owner.getTranslation("settings.users.create"), event ->
        passwords.matching().ifPresent(password -> {
          dialog.close();
          onSubmit.accept(new NewUser(username.getValue(), password, role.getValue()));
        }));
    save.setId("user-create-save");
    open(dialog, owner, save, new FormLayout(username, role, passwords.password, passwords.confirmation));
  }

  static void resetPassword(Component owner, String username, Consumer<char[]> onSubmit) {
    Dialog dialog = new Dialog();
    dialog.setId("user-reset-dialog");
    dialog.setHeaderTitle(owner.getTranslation("settings.users.resetTitle", username));
    PasswordFields passwords = new PasswordFields(owner, "user-reset");
    Button save = new Button(owner.getTranslation("settings.users.reset"), event ->
        passwords.matching().ifPresent(password -> {
          dialog.close();
          onSubmit.accept(password);
        }));
    save.setId("user-reset-save");
    open(dialog, owner, save, new FormLayout(passwords.password, passwords.confirmation));
  }

  private static void open(Dialog dialog, Component owner, Button save, FormLayout fields) {
    save.addThemeVariants(ButtonVariant.AURA_PRIMARY);
    Button cancel = new Button(owner.getTranslation("settings.cancel"), event -> dialog.close());
    dialog.add(fields);
    dialog.getFooter().add(cancel, save);
    dialog.open();
  }

  /** A password and its confirmation; never filled from the server. */
  private static final class PasswordFields {

    private final Component owner;
    private final PasswordField password = new PasswordField();
    private final PasswordField confirmation = new PasswordField();

    private PasswordFields(Component owner, String idPrefix) {
      this.owner = owner;
      password.setId(idPrefix + "-password");
      password.setLabel(owner.getTranslation("settings.users.password"));
      password.setHelperText(owner.getTranslation("setup.password.helper"));
      password.setRevealButtonVisible(false);
      confirmation.setId(idPrefix + "-confirm");
      confirmation.setLabel(owner.getTranslation("settings.users.confirmPassword"));
      confirmation.setRevealButtonVisible(false);
    }

    /** The password when both fields match; clears both fields either way. */
    private Optional<char[]> matching() {
      char[] first = password.getValue().toCharArray();
      char[] second = confirmation.getValue().toCharArray();
      password.clear();
      confirmation.clear();
      boolean same = Arrays.equals(first, second);
      Arrays.fill(second, '\0');
      confirmation.setInvalid(!same);
      confirmation.setErrorMessage(owner.getTranslation("settings.passwordMismatch"));
      if (!same) {
        Arrays.fill(first, '\0');
        return Optional.empty();
      }
      return Optional.of(first);
    }
  }
}
