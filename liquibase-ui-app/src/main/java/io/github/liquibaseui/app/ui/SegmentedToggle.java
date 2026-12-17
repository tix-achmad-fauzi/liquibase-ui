package io.github.liquibaseui.app.ui;

import com.vaadin.flow.component.radiobutton.RadioButtonGroup;
import com.vaadin.flow.component.radiobutton.RadioGroupVariant;
import com.vaadin.flow.data.renderer.TextRenderer;
import java.util.Collection;
import java.util.Objects;
import java.util.function.Function;

/**
 * A target or mode selector drawn as a joined button group. It is a {@link RadioButtonGroup}
 * restyled by {@code lbui-segmented}, so value binding, keyboard arrows and labels stay the Vaadin
 * ones; exactly one item is always selected once a value is set.
 */
public class SegmentedToggle<T> extends RadioButtonGroup<T> {

  public SegmentedToggle(String ariaLabel, Collection<T> items, Function<T, String> labels) {
    Objects.requireNonNull(labels, "labels is required");
    setAriaLabel(Objects.requireNonNull(ariaLabel, "ariaLabel is required"));
    addThemeVariants(RadioGroupVariant.AURA_HORIZONTAL);
    addClassName("lbui-segmented");
    setItems(Objects.requireNonNull(items, "items is required"));
    setRenderer(new TextRenderer<>(labels::apply));
    if (!items.isEmpty()) {
      setValue(items.iterator().next());
    }
  }
}
