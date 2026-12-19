package io.github.liquibaseui.app.view.rollback;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.datetimepicker.DateTimePicker;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.textfield.IntegerField;
import io.github.liquibaseui.app.ui.BackgroundTasks;
import io.github.liquibaseui.app.ui.SegmentedToggle;
import io.github.liquibaseui.core.domain.operation.RollbackTarget;
import io.github.liquibaseui.core.domain.operation.RollbackTarget.Selector;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.service.StatusService;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Rollback method (By count, By tag, By date) and its value. The date is entered and read as UTC,
 * the zone of {@link RollbackTarget#dateUtc()}, and labelled so. An incomplete value yields no
 * target. The tag is picked from the suggestions or typed freely.
 */
class RollbackTargetInput extends Composite<Div> {

  private static final Logger LOG = LoggerFactory.getLogger(RollbackTargetInput.class);

  private final SegmentedToggle<Selector> method;
  private final IntegerField count = new IntegerField();
  private final ComboBox<String> tag = new ComboBox<>();
  private final DateTimePicker date = new DateTimePicker();
  private final Div countGroup;
  private final Div tagGroup;
  private final Div dateGroup;
  private final Runnable onChange;
  private boolean replacingSuggestions;
  private BackgroundTasks.Handle loadingTags = BackgroundTasks.Handle.NONE;

  RollbackTargetInput(Runnable onChange) {
    this.onChange = Objects.requireNonNull(onChange, "onChange is required");
    method = new SegmentedToggle<>(getTranslation("rollback.method"),
        List.of(Selector.COUNT, Selector.TAG, Selector.DATE),
        selector -> getTranslation("rollback.method." + selector.name().toLowerCase(Locale.ROOT)));
    method.setId("rollback-method");
    method.setItemLabelGenerator(selector -> getTranslation("rollback.method." + selector.name().toLowerCase(Locale.ROOT)));
    count.setId("rollback-count");
    count.setMin(1);
    count.setStepButtonsVisible(true);
    count.setValue(1);
    tag.setId("rollback-tag");
    tag.setHelperText(getTranslation("rollback.tag.helper"));
    tag.setAllowCustomValue(true);
    tag.addCustomValueSetListener(event -> tag.setValue(event.getDetail()));
    date.setId("rollback-date");
    date.setHelperText(getTranslation("rollback.date.helper"));
    method.addValueChangeListener(event -> changed());
    count.addValueChangeListener(event -> changed());
    tag.addValueChangeListener(event -> {
      if (!replacingSuggestions) {
        changed();
      }
    });
    date.addValueChangeListener(event -> changed());
    tag.setWidth("380px");
    tag.setMaxWidth("100%");
    // The visible captions are the lbui-labelled spans; the aria labels keep the fields named for assistive tech.
    count.setAriaLabel(getTranslation("rollback.count"));
    tag.setAriaLabel(getTranslation("rollback.tag"));
    date.setAriaLabel(getTranslation("rollback.date"));
    countGroup = labelled("rollback.count", count);
    tagGroup = labelled("rollback.tag", tag);
    dateGroup = labelled("rollback.date", date);
    Div content = getContent();
    content.setId("rollback-target-input");
    content.addClassName("lbui-target-bar-inline");
    content.add(labelled("rollback.method", method), countGroup, tagGroup, dateGroup);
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

  /**
   * Replaces the suggestions with the connection's tags, cancelling an older read. Suggestions are a
   * convenience: a failed read leaves the list empty and a tag can still be typed.
   */
  void loadTagSuggestions(BackgroundTasks backgroundTasks, StatusService statusService, ConnectionId connectionId) {
    loadingTags.cancel();
    setTagSuggestions(List.of());
    loadingTags = backgroundTasks.run(this, () -> readTags(statusService, connectionId), this::setTagSuggestions);
  }

  private static List<String> readTags(StatusService statusService, ConnectionId connectionId) {
    try {
      return statusService.tags(connectionId);
    } catch (RuntimeException exception) {
      LOG.warn("Could not read the tags of connection {}: {}", connectionId.value(), exception.getClass().getName());
      return List.of();
    }
  }

  /** Offers {@code tags} in the given order; the entered tag stays, listed or not. */
  void setTagSuggestions(List<String> tags) {
    String entered = tag.getValue();
    replacingSuggestions = true;
    try {
      tag.setItems(tags);
      tag.setValue(entered);
    } finally {
      replacingSuggestions = false;
    }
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
    countGroup.setVisible(selector == Selector.COUNT);
    tagGroup.setVisible(selector == Selector.TAG);
    dateGroup.setVisible(selector == Selector.DATE);
  }

  /** A control under a small secondary caption, the same look as the other labelled groups of the row. */
  private Div labelled(String labelKey, Component control) {
    Span label = new Span(getTranslation(labelKey));
    label.addClassName("lbui-labelled-label");
    Div group = new Div(label, control);
    group.addClassName("lbui-labelled");
    return group;
  }
}
