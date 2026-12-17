package io.github.liquibaseui.app.ui;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import com.vaadin.flow.component.card.Card;
import com.vaadin.flow.component.html.Span;
import org.junit.jupiter.api.Test;

class PanelTest {

  @Test
  void panel_showsTitleSubtitleActionsAndBody() {
    Panel panel = new Panel("Matrix");
    Span action = new Span("Refresh");
    Span body = new Span("rows");
    panel.setSubtitle("sub");
    panel.setActions(action);
    panel.add(body);
    Card card = card(panel);
    assertThat(card.getTitleAsText()).isEqualTo("Matrix");
    assertThat(card.getClassNames()).contains("lbui-panel");
    assertThat(card.getHeaderSuffix()).isSameAs(action);
    assertThat(card.getSubtitle()).isInstanceOf(Span.class);
    assertThat(card.getChildren()).contains(body);
  }

  @Test
  void blankSubtitle_clearsIt() {
    Panel panel = new Panel("t");
    panel.setSubtitle("x");
    panel.setSubtitle(" ");
    assertThat(card(panel).getSubtitle()).isNull();
  }

  @Test
  void removeAll_dropsTheBody() {
    Panel panel = new Panel("t");
    panel.add(new Span("a"));
    panel.removeAll();
    assertThat(card(panel).getChildren()).isEmpty();
  }

  @Test
  void nullTitle_isRejected() {
    assertThatNullPointerException().isThrownBy(() -> new Panel(null)).withMessage("title is required");
  }

  private static Card card(Panel panel) {
    return (Card) panel.getChildren().findFirst().orElseThrow();
  }
}
