package io.github.liquibaseui.app.view.rollback;

import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.datetimepicker.DateTimePicker;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.TextField;
import io.github.liquibaseui.app.ui.SegmentedToggle;
import io.github.liquibaseui.core.domain.operation.RollbackTarget;
import io.github.liquibaseui.core.domain.operation.RollbackTarget.Selector;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/**
 * Rollback method (By count, By tag, By date) and its value. The date is entered and read as UTC,
 * the zone of {@link RollbackTarget#dateUtc()}, and labelled so. An incomplete value yields no
 * target.
 */
class RollbackTargetInput extends Composite<Div> {

  private final SegmentedToggle<Selector> method;
  private final IntegerField count = new IntegerField();
  private final TextField tag = new TextField();
  private final DateTimePicker date = new DateTimePicker();
  private final Runnable onChange;

  RollbackTargetInput(Runnable onChange) {
    this.onChange = Objects.requireNonNull(onChange, "onChange is required");
    method = new SegmentedToggle<>(getTranslation("rollback.method"),
        List.of(Selector.COUNT, Selector.TAG, Selector.DATE),
        selector -> getTranslation("rollback.method." + selector.name().toLowerCase(Locale.ROOT)));
    method.setId("rollback-method");
    method.setItemLabelGenerator(selector -> getTranslation("rollback.method." + selector.name().toLowerCase(Locale.ROOT)));
    count.setId("rollback-count");
    count.setLabel(getTranslation("rollback.count"));
    count.setMin(1);
    count.setStepButtonsVisible(true);
    count.setValue(1);
    tag.setId("rollback-tag");
    tag.setLabel(getTranslation("rollback.tag"));
    date.setId("rollback-date");
    date.setLabel(getTranslation("rollback.date"));
    date.setHelperText(getTranslation("rollback.date.helper"));
    method.addValueChangeListener(event -> changed());
    count.addValueChangeListener(event -> changed());
    tag.addValueChangeListener(event -> changed());
    date.addValueChangeListener(event -> changed());
    Span label = new Span(getTranslation("rollback.method"));
    label.addClassName("lbui-eyebrow");
    Div content = getContent();
    content.setId("rollback-target-input");
    content.addClassName("lbui-target-bar");
    content.add(label, method, count, tag, date);
    showField();
  }

  /** The target for the entered method and value; empty while the value is missing or invalid. */
  Optional<RollbackTarget> target() {
    Selector selector = method.getValue();
    if (selector == null) {
      return Optional.empty();
    }
    return switch (selector) {
      case COUNT -> Optional.ofNullable(count.getValue()).filter(value -> value >= 1).map(RollbackTarget::byCount);
      case TAG -> Optional.ofNullable(tag.getValue()).map(String::trim).filter(value -> !value.isEmpty())
          .map(RollbackTarget::byTag);
      case DATE -> Optional.ofNullable(date.getValue()).map(RollbackTargetInput::utc).map(RollbackTarget::byDate);
    };
  }

  private static Instant utc(LocalDateTime value) {
    return value.toInstant(ZoneOffset.UTC);
  }

  private void changed() {
    showField();
    onChange.run();
  }

  private void showField() {
    Selector selector = method.getValue();
    count.setVisible(selector == Selector.COUNT);
    tag.setVisible(selector == Selector.TAG);
    date.setVisible(selector == Selector.DATE);
  }
}
