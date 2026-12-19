package io.github.liquibaseui.app.ui;

import static org.assertj.core.api.Assertions.assertThat;

import com.vaadin.flow.component.html.Span;
import org.junit.jupiter.api.Test;

class PillBannerTest {

  @Test
  void pill_defaultsToNeutralAndSwitchesKind() {
    Pill pill = new Pill("rank 1");
    assertThat(pill.getText()).isEqualTo("rank 1");
    assertThat(pill.getClassNames()).containsExactly("lbui-pill");
    pill.setKind(Pill.Kind.ERROR);
    assertThat(pill.getClassNames()).containsExactlyInAnyOrder("lbui-pill", "lbui-pill--error");
    pill.setKind(Pill.Kind.WARNING);
    assertThat(pill.getClassNames()).containsExactlyInAnyOrder("lbui-pill", "lbui-pill--warning");
    pill.setKind(Pill.Kind.NEUTRAL);
    assertThat(pill.getClassNames()).containsExactly("lbui-pill");
  }

  @Test
  void banner_carriesKindClassRoleAndText() {
    Banner banner = new Banner(Banner.Kind.WARNING, "Driver missing");
    banner.add(new Span("org.example:driver:1.0"));
    String html = banner.getElement().getOuterHTML();
    assertThat(banner.getElement().getClassList()).contains("lbui-banner", "lbui-banner--warning");
    assertThat(banner.getElement().getAttribute("role")).isEqualTo("alert");
    assertThat(html).contains("Driver missing").contains("org.example:driver:1.0");
    assertThat(new Banner(Banner.Kind.INFO, "x").getElement().getAttribute("role")).isEqualTo("status");
    assertThat(banner.kind()).isEqualTo(Banner.Kind.WARNING);
  }

  @Test
  void successBanner_isAGreenStatusRegion() {
    Banner banner = new Banner(Banner.Kind.SUCCESS, "Executed. Audit id: 42");
    assertThat(banner.getElement().getClassList()).contains("lbui-banner", "lbui-banner--success");
    assertThat(banner.getElement().getAttribute("role")).isEqualTo("status");
    assertThat(banner.getElement().getOuterHTML()).contains("Executed. Audit id: 42");
    assertThat(banner.kind()).isEqualTo(Banner.Kind.SUCCESS);
  }
}
