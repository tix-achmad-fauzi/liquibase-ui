package io.github.liquibaseui.app.ui;

import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Pre;
import java.util.Objects;

/**
 * An SQL or code {@code <pre>} with an optional copy button. The caller passes text that is already
 * redacted: nothing here sanitises it. The text is set as text content, never as HTML.
 */
public class CodeBlock extends Composite<Div> {

  private final Pre pre = new Pre();

  public CodeBlock(String code) {
    pre.addClassName("lbui-mono");
    getContent().addClassName("lbui-code");
    getContent().add(pre);
    setCode(code);
  }

  public void setCode(String code) {
    pre.setText(Objects.requireNonNull(code, "code is required"));
  }

  public String code() {
    return pre.getText();
  }

  /**
   * Adds a small secondary copy button labelled {@code label} to the right of the code. It puts the
   * current text on the clipboard.
   */
  public CodeBlock withCopyButton(String label) {
    Button copy = new Button(Objects.requireNonNull(label, "label is required"));
    copy.addThemeVariants(ButtonVariant.SMALL);
    copy.addClassName("lbui-code-copy");
    getContent().addClassName("lbui-code--with-copy");
    copy.addClickListener(event -> UI.getCurrent().getPage()
        .executeJs("navigator.clipboard && navigator.clipboard.writeText($0)", pre.getText()));
    getContent().add(copy);
    return this;
  }
}
