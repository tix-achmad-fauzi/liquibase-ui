package io.github.liquibaseui.app.view.locks;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Paragraph;
import io.github.liquibaseui.app.ui.TypedConfirmationField;
import io.github.liquibaseui.app.view.locks.LockLoader.Row;
import java.util.Objects;

/**
 * Confirms a lock release (AC16). On a protected environment the exact connection name must be
 * typed first: Release stays disabled until it matches, and the match is checked again on click.
 * Releasing a lock that a live run still holds lets a second run start, so the dialog says so.
 */
class ReleaseLockDialog extends Dialog {

  private final TypedConfirmationField confirmation = new TypedConfirmationField();
  private final Button release = new Button();
  private final boolean protectedEnvironment;
  private final Runnable onConfirm;

  ReleaseLockDialog(Row row, Runnable onConfirm) {
    this.protectedEnvironment = row.protectedEnvironment();
    this.onConfirm = Objects.requireNonNull(onConfirm, "onConfirm is required");
    setId("locks-release-dialog");
    setHeaderTitle(getTranslation("locks.release.title", row.connection().name()));
    Paragraph text = new Paragraph(getTranslation("locks.release.text",
        row.lock().lockedBy() == null ? getTranslation("locks.none") : row.lock().lockedBy()));
    confirmation.setId("locks-release-confirmation");
    confirmation.setExpected(row.connection().name());
    confirmation.setVisible(protectedEnvironment);
    confirmation.addValueChangeListener(event -> release.setEnabled(confirmed()));
    add(text, confirmation);
    setWidth("min(36rem, 90vw)");

    Button cancel = new Button(getTranslation("locks.release.cancel"), event -> close());
    cancel.setId("locks-release-cancel");
    cancel.addThemeVariants(ButtonVariant.AURA_TERTIARY);
    release.setId("locks-release-confirm");
    release.setText(getTranslation("locks.release.confirm"));
    release.addThemeVariants(ButtonVariant.PRIMARY, ButtonVariant.ERROR);
    release.addClickListener(event -> confirm());
    release.setEnabled(confirmed());
    getFooter().add(cancel, release);
  }

  private boolean confirmed() {
    return !protectedEnvironment || confirmation.isConfirmed();
  }

  private void confirm() {
    // Server-side re-check: a disabled button is not a security boundary.
    if (!confirmed()) {
      return;
    }
    close();
    onConfirm.run();
  }
}
