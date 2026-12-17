package io.github.liquibaseui.app.ui;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class SegmentedToggleTest {

  @Test
  void toggle_selectsFirstItemAndReportsValueChanges() {
    SegmentedToggle<String> toggle = new SegmentedToggle<>("Target", List.of("staging", "production"), String::toUpperCase);
    List<String> seen = new ArrayList<>();
    toggle.addValueChangeListener(event -> seen.add(event.getValue()));
    assertThat(toggle.getValue()).isEqualTo("staging");
    assertThat(toggle.getClassNames()).contains("lbui-segmented");
    assertThat(toggle.getAriaLabel()).contains("Target");
    assertThat(toggle.getItemLabelGenerator()).isNotNull();
    toggle.setValue("production");
    assertThat(seen).containsExactly("production");
    assertThat(toggle.getThemeNames()).contains("horizontal");
  }

  @Test
  void emptyToggle_hasNoValue() {
    SegmentedToggle<String> toggle = new SegmentedToggle<>("Mode", List.of(), String::valueOf);
    assertThat(toggle.getValue()).isNull();
  }

  /**
   * Arrow-key selection runs in the browser: the toggle must stay a plain Vaadin radio group (no
   * custom keyboard code) with one radio per item, so Vaadin's own arrow/Tab handling applies.
   */
  @Test
  void toggle_staysARadioGroupWithOneRadioPerItem() {
    SegmentedToggle<String> toggle = new SegmentedToggle<>("Mode", List.of("count", "tag", "date"), String::toUpperCase);
    assertThat(toggle).isInstanceOf(com.vaadin.flow.component.radiobutton.RadioButtonGroup.class);
    assertThat(toggle.getListDataView().getItems()).containsExactly("count", "tag", "date");
    assertThat(toggle.getAriaLabel()).contains("Mode");
  }
}
