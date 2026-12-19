package io.github.liquibaseui.app.view.promote;

import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;
import io.github.liquibaseui.app.view.promote.PromoteLoader.Target;
import io.github.liquibaseui.core.domain.operation.OperationPlan;

/** The optional user tag of a promotion; empty keeps the automatic {@code liquibase-ui/...} tag. */
class PromotionTagField extends TextField {

  PromotionTagField(Runnable onChange) {
    setId("promote-tag");
    setValueChangeMode(ValueChangeMode.EAGER);
    setClearButtonVisible(true);
    setWidth("380px");
    setMaxWidth("100%");
    addValueChangeListener(event -> onChange.run());
  }

  @Override
  protected void onAttach(AttachEvent attachEvent) {
    super.onAttach(attachEvent);
    setLabel(getTranslation("promote.tag.label"));
    setHelperText(getTranslation("promote.tag.helper"));
    setErrorMessage(getTranslation("promote.tag.invalid"));
  }

  /**
   * Shows the field for a JDBC target, whose {@code DATABASECHANGELOG} takes the tag; hidden for other
   * engines and while there is no target ({@code null}).
   */
  void showFor(Target target) {
    setVisible(target != null && target.connection().engine().capabilities().supportsJdbc());
  }

  /** The tag to promote with, {@code null} for the automatic one or while the field is hidden. */
  String promotionTag() {
    String value = getValue().trim();
    return isVisible() && !value.isEmpty() ? value : null;
  }

  /** Marks the field when the tag is not usable, and returns whether it is. */
  boolean check() {
    boolean valid = OperationPlan.isValidPromotionTag(promotionTag());
    setInvalid(!valid);
    return valid;
  }
}
