package io.github.liquibaseui.app.layout;

import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.contextmenu.MenuItem;
import com.vaadin.flow.component.contextmenu.SubMenu;
import com.vaadin.flow.component.menubar.MenuBar;
import com.vaadin.flow.component.menubar.MenuBarVariant;
import io.github.liquibaseui.core.domain.user.Role;
import java.util.Objects;

/** Navbar menu with the signed-in username, the role and sign-out. */
public class UserMenu extends Composite<MenuBar> {

  public UserMenu(String username, Role role, Runnable signOut) {
    Objects.requireNonNull(username, "username is required");
    Objects.requireNonNull(signOut, "signOut is required");
    MenuBar menu = getContent();
    menu.setId("user-menu");
    menu.addThemeVariants(MenuBarVariant.AURA_TERTIARY);
    MenuItem user = menu.addItem(username);
    SubMenu items = user.getSubMenu();
    if (role != null) {
      MenuItem roleItem = items.addItem(getTranslation("shell.userMenu.role", getTranslation("shell.role." + role.name())));
      roleItem.setEnabled(false);
    }
    items.addItem(getTranslation("shell.userMenu.signOut"), event -> signOut.run());
  }
}
