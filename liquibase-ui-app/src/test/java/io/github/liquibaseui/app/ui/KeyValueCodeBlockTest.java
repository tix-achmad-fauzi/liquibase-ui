package io.github.liquibaseui.app.ui;

import static org.assertj.core.api.Assertions.assertThat;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.Span;
import org.junit.jupiter.api.Test;

class KeyValueCodeBlockTest {

  @Test
  void keyValueGrid_rendersCellsAndDashesForBlankValues() {
    KeyValueGrid grid = new KeyValueGrid().add("Engine", "postgresql").add("Host", " ").add("Chip", new Span("ok"));
    String html = grid.getElement().getOuterHTML();
    assertThat(grid.getElement().getClassList()).contains("lbui-kv");
    assertThat(html).contains("Engine").contains("postgresql").contains("Host").contains("—").contains("ok");
    assertThat(grid.getElement().getChildCount()).isEqualTo(3);
    grid.removeAll();
    assertThat(grid.getElement().getChildCount()).isZero();
  }

  @Test
  void codeBlock_keepsTextAsTextAndAddsCopyOnRequest() {
    CodeBlock block = new CodeBlock("select '<b>x</b>';");
    assertThat(block.code()).isEqualTo("select '<b>x</b>';");
    assertThat(block.getElement().getOuterHTML()).contains("&lt;b&gt;").doesNotContain("<b>x");
    assertThat(block.getElement().getChildCount()).isEqualTo(1);
    block.withCopyButton("Copy");
    assertThat(block.getElement().getChildCount()).isEqualTo(2);
    assertThat(block.getElement().getOuterHTML()).contains("Copy");
    assertThat(block.getElement().getClassList()).contains("lbui-code--with-copy");
    assertThat(block.getElement().getChild(0).getTag()).isEqualTo("pre");
    Button copy = (Button) block.getElement().getChild(1).getComponent().orElseThrow();
    assertThat(copy.getText()).isEqualTo("Copy");
    assertThat(copy.getIcon()).as("no icon").isNull();
    assertThat(copy.getThemeNames()).as("secondary, small").containsExactly("small");
    assertThat(copy.hasClassName("lbui-code-copy")).isTrue();
    block.setCode("select 1;");
    assertThat(block.code()).isEqualTo("select 1;");
  }
}
