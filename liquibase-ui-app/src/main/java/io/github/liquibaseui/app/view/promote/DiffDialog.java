package io.github.liquibaseui.app.view.promote;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import io.github.liquibaseui.app.ui.CodeBlock;

/**
 * "View diff" of a drifted changeset: the checksum recorded where it was deployed next to the
 * checksum of the file today. Only checksums are shown, never SQL text, so nothing needs redacting.
 */
class DiffDialog extends Dialog {

  DiffDialog(String changesetId, String recorded, String current) {
    setId("promote-diff-dialog");
    setHeaderTitle(getTranslation("promote.diff.title", changesetId));
    Div sides = new Div(side("promote.diff.recorded", recorded, "recorded"), side("promote.diff.current", current, "current"));
    sides.addClassName("lbui-diff");
    add(sides);
    setWidth("min(680px, 90vw)");
    Button close = new Button(getTranslation("promote.diff.close"), event -> close());
    close.setId("promote-diff-close");
    close.addThemeVariants(ButtonVariant.AURA_TERTIARY);
    getFooter().add(close);
  }

  /** {@code tone}: "recorded" is tinted red, "current" green. */
  private Div side(String titleKey, String checksum, String tone) {
    Span title = new Span(getTranslation(titleKey));
    title.addClassName("lbui-eyebrow");
    Div side = new Div(title, new CodeBlock(checksum));
    side.addClassName("lbui-diff-side--" + tone);
    return side;
  }
}
