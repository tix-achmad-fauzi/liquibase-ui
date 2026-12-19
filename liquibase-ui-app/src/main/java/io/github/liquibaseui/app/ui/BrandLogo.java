package io.github.liquibaseui.app.ui;

import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.html.Span;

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
  public static final String MARK = "brand/mark.svg";
  public static final String MARK_DARK = "brand/mark-dark.svg";

  public BrandLogo() {
    this(LOGO, LOGO_DARK);
  }

  private BrandLogo(String lightSource, String darkSource) {
    String alt = getTranslation("shell.brand");
    Image light = new Image(lightSource, alt);
    light.addClassName("lbui-logo-light");
    Image dark = new Image(darkSource, alt);
    dark.addClassName("lbui-logo-dark");
    add(light, dark);
    addClassName("lbui-logo");
  }

  /** The sign-in and setup brand row: the mark, the bold product name and the subtitle beside it. */
  public static Div authRow(String name, String subtitle) {
    BrandLogo mark = mark();
    mark.setId("auth-logo");
    mark.addClassName("lbui-auth-mark");
    Span title = new Span(name);
    title.addClassName("lbui-auth-name");
    Span tagline = new Span(subtitle);
    tagline.addClassName("lbui-auth-tagline");
    Div row = new Div(mark, title, tagline);
    row.addClassName("lbui-auth-brand-row");
    return row;
  }

  /** The square mark without the wordmark, for the sign-in brand row (the name is set beside it as text). */
  public static BrandLogo mark() {
    return new BrandLogo(MARK, MARK_DARK);
  }
}
