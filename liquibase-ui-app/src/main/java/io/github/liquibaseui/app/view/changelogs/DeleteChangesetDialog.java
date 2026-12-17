package io.github.liquibaseui.app.view.changelogs;

import com.vaadin.flow.component.confirmdialog.ConfirmDialog;
import io.github.liquibaseui.core.domain.changelog.ChangesetKey;
import java.util.Objects;

/** Asks before a pending changeset is deleted. Cancel and Escape change nothing. */
class DeleteChangesetDialog extends ConfirmDialog {

  DeleteChangesetDialog(ChangesetKey key, Runnable onConfirm) {
    Objects.requireNonNull(key, "key is required");
    Objects.requireNonNull(onConfirm, "onConfirm is required");
    setId("changelogs-delete-dialog");
    addClassName("lbui-confirm-dialog");
    setHeader(getTranslation("changelogs.delete.header"));
    setText(getTranslation("changelogs.delete.text", key.id(), key.author(), key.path().toString().replace('\\', '/')));
    setConfirmText(getTranslation("changelogs.delete.confirm"));
    setConfirmButtonTheme("error primary");
    setCancelable(true);
    setCancelText(getTranslation("changelogs.delete.cancel"));
    addConfirmListener(event -> onConfirm.run());
  }
}
