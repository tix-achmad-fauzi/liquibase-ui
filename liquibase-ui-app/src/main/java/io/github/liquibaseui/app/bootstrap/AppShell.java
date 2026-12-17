package io.github.liquibaseui.app.bootstrap;

import com.vaadin.flow.component.dependency.StyleSheet;
import com.vaadin.flow.component.page.AppShellConfigurator;
import com.vaadin.flow.component.page.ColorScheme;
import com.vaadin.flow.component.page.Push;
import com.vaadin.flow.server.AppShellSettings;
import com.vaadin.flow.shared.communication.PushMode;
import com.vaadin.flow.shared.ui.Transport;
import com.vaadin.flow.theme.aura.Aura;
import io.github.liquibaseui.app.ui.BrandLogo;

/**
 * Page-level configuration: server push for background results, the Aura theme (loaded first) and
 * the liquibase-ui token stylesheet. Light is the default color scheme; users switch per session.
 * The tab icon is the brand mark; it follows the operating system's light or dark setting.
 */
@Push(value = PushMode.AUTOMATIC, transport = Transport.WEBSOCKET_XHR)
@StyleSheet(Aura.STYLESHEET)
@StyleSheet(AppShell.APP_STYLESHEET)
@ColorScheme(ColorScheme.Value.LIGHT)
public class AppShell implements AppShellConfigurator {

  public static final String APP_STYLESHEET = "styles/liquibase-ui.css";

  @Override
  public void configurePage(AppShellSettings settings) {
    settings.addFavIcon("icon", BrandLogo.FAVICON, "any");
  }
}
