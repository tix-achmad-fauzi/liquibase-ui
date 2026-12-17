package io.github.liquibaseui.app.layout;

import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.router.RouterLink;
import io.github.liquibaseui.app.view.settings.SettingsView;

/**
 * Drawer footer with the shared vault's state, shown to everyone (docs/v7/TECH.md §6.1). Only an
 * ADMIN sees the link to unlock it in Settings, and only while it is locked.
 */
public class VaultStatusFooter extends Div {

  private final Span dot = new Span();
  private final Span status = new Span();
  private final RouterLink unlock;

  public VaultStatusFooter() {
    setId("vault-status-footer");
    addClassName("lbui-vault-status");
    dot.addClassName("lbui-vault-dot");
    status.setId("vault-status");
    unlock = new RouterLink(getTranslation("shell.vaultUnlockAction"), SettingsView.class);
    unlock.setId("vault-unlock-link");
    add(dot, status, unlock);
    show(false, false);
  }

  public void show(boolean unlocked, boolean admin) {
    status.setText(getTranslation(unlocked ? "shell.vaultUnlocked" : "shell.vaultLocked"));
    dot.getElement().setAttribute("data-state", unlocked ? "unlocked" : "locked");
    unlock.setVisible(admin && !unlocked);
  }
}
