package io.github.liquibaseui.app.view.settings;

import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.badge.Badge;
import com.vaadin.flow.component.badge.BadgeVariant;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.card.Card;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.textfield.PasswordField;
import io.github.liquibaseui.app.ui.BackgroundTasks;
import io.github.liquibaseui.core.port.SecretStore;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.function.BooleanSupplier;
import java.util.function.BiConsumer;

/**
 * The shared vault (ADMIN only, docs/v7/TECH.md §6.1): status, manual unlock with the master
 * password, and lock. The vault re-locks after the configured idle time without use by anyone.
 *
 * <p>The master password goes from the field straight to {@link SecretStore#unlock} (which wipes it)
 * and the field is cleared at once; it is never stored. A wrong password is the typed
 * {@code VAULT_PASSWORD_INVALID} error, shown by {@link BackgroundTasks}. While no vault file
 * exists yet, the first unlock creates the vault, so the password must be typed twice.
 */
class VaultSection extends Composite<Card> {

  private final SecretStore secretStore;
  private final BackgroundTasks backgroundTasks;
  private final Duration idleTimeout;
  private final Path vaultFile;
  private final BooleanSupplier requireAdmin;
  private final BiConsumer<String, NotificationVariant> notifier;
  private final Runnable onChanged;
  private final Badge status = new Badge();
  private final PasswordField masterPassword = new PasswordField();
  private final PasswordField confirmPassword = new PasswordField();
  private final Paragraph createHint = new Paragraph();
  private final Button unlock = new Button();
  private final Button lock = new Button();

  VaultSection(
      SecretStore secretStore,
      BackgroundTasks backgroundTasks,
      Duration idleTimeout,
      Path vaultFile,
      BooleanSupplier requireAdmin,
      BiConsumer<String, NotificationVariant> notifier,
      Runnable onChanged
  ) {
    this.secretStore = secretStore;
    this.backgroundTasks = backgroundTasks;
    this.idleTimeout = idleTimeout;
    this.vaultFile = vaultFile;
    this.requireAdmin = requireAdmin;
    this.notifier = notifier;
    this.onChanged = onChanged;
    Card card = getContent();
    card.addClassNames("lbui-panel", "lbui-panel--padded");
    card.setId("settings-vault");
    card.setTitle(getTranslation("settings.vault.title"));
    status.setId("vault-state");
    card.setHeaderSuffix(status);

    masterPassword.setId("vault-master-password");
    masterPassword.setLabel(getTranslation("settings.vault.masterPassword"));
    masterPassword.setRevealButtonVisible(false);
    confirmPassword.setId("vault-confirm-password");
    confirmPassword.setLabel(getTranslation("settings.vault.confirmPassword"));
    confirmPassword.setRevealButtonVisible(false);
    createHint.setId("vault-create-hint");
    createHint.setText(getTranslation("settings.vault.createHint"));
    unlock.setId("vault-unlock");
    unlock.setText(getTranslation("settings.vault.unlock"));
    unlock.addThemeVariants(ButtonVariant.AURA_PRIMARY);
    unlock.addClickListener(event -> unlock());
    lock.setId("vault-lock");
    lock.setText(getTranslation("settings.vault.lock"));
    lock.addClickListener(event -> lock());
    Paragraph timeout = new Paragraph(getTranslation("settings.vault.idleTimeout", idleTimeout.toMinutes()));
    timeout.setId("vault-idle-timeout");
    card.add(timeout, createHint, new HorizontalLayout(masterPassword, confirmPassword), new HorizontalLayout(unlock, lock));
    refresh();
  }

  /** Shows the current state; the unlock form only while locked. */
  void refresh() {
    boolean unlocked = secretStore.isUnlocked();
    boolean creating = !unlocked && !Files.exists(vaultFile);
    status.setText(getTranslation(unlocked ? "shell.vaultUnlocked" : "shell.vaultLocked"));
    status.removeThemeVariants(BadgeVariant.SUCCESS, BadgeVariant.WARNING);
    status.addThemeVariants(unlocked ? BadgeVariant.SUCCESS : BadgeVariant.WARNING);
    masterPassword.setVisible(!unlocked);
    confirmPassword.setVisible(creating);
    createHint.setVisible(creating);
    unlock.setVisible(!unlocked);
    unlock.setEnabled(true);
    lock.setVisible(unlocked);
  }

  private void unlock() {
    if (!requireAdmin.getAsBoolean()) {
      return;
    }
    char[] password = masterPassword.getValue().toCharArray();
    char[] confirmation = confirmPassword.getValue().toCharArray();
    masterPassword.clear();
    confirmPassword.clear();
    boolean creating = confirmPassword.isVisible();
    boolean mismatch = creating && !Arrays.equals(password, confirmation);
    Arrays.fill(confirmation, '\0');
    if (password.length == 0 || mismatch) {
      Arrays.fill(password, '\0');
      confirmPassword.setInvalid(mismatch);
      confirmPassword.setErrorMessage(getTranslation("settings.passwordMismatch"));
      masterPassword.setInvalid(!mismatch);
      masterPassword.setErrorMessage(getTranslation("settings.required"));
      return;
    }
    masterPassword.setInvalid(false);
    confirmPassword.setInvalid(false);
    unlock.setEnabled(false);
    backgroundTasks.run(this, () -> {
      secretStore.unlock(password, idleTimeout);
      return true;
    }, done -> {
      notifier.accept("settings.vault.unlocked", NotificationVariant.SUCCESS);
      refresh();
      onChanged.run();
    }, this::refresh);
  }

  private void lock() {
    if (!requireAdmin.getAsBoolean()) {
      return;
    }
    secretStore.lock();
    notifier.accept("settings.vault.locked", NotificationVariant.SUCCESS);
    refresh();
    onChanged.run();
  }
}
