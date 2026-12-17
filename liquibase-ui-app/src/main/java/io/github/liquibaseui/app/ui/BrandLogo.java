package io.github.liquibaseui.app.ui;

import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Image;

/**
 * The liquibase-ui wordmark (sources in {@code docs/brand/}). It holds the light and the dark
 * variant; the stylesheet shows the one that matches the page's color scheme ({@code theme="dark"}
 * on {@code <html>}, set by {@link com.vaadin.flow.component.page.Page#setColorScheme}). The files
 * are served anonymously from {@code /brand/}, so the login and setup pages can show it too.
 */
public class BrandLogo extends Div {

  public static final String LOGO = "brand/logo.svg";
  public static final String LOGO_DARK = "brand/logo-dark.svg";
  public static final String FAVICON = "brand/favicon.svg";

  public BrandLogo() {
    String alt = getTranslation("shell.brand");
    Image light = new Image(LOGO, alt);
    light.addClassName("lbui-logo-light");
    Image dark = new Image(LOGO_DARK, alt);
    dark.addClassName("lbui-logo-dark");
    add(light, dark);
    addClassName("lbui-logo");
  }
}
