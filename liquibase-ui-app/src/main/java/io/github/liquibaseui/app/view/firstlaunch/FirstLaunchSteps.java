package io.github.liquibaseui.app.view.firstlaunch;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;

/**
 * Empty state and the three numbered steps of mockup 10. Each step shows an example with a Copy
 * button that writes it to the browser clipboard ({@code navigator.clipboard}).
 */
class FirstLaunchSteps extends Composite<Div> {

  static final int NOTIFICATION_DURATION_MS = 3000;

  private final Span driverScanState = new Span();

  FirstLaunchSteps() {
    Div root = getContent();
    root.addClassName("lbui-first-launch");
    root.add(emptyState(), step(1), step(2), step(3));
    driverScanState.setId("driver-scan-state");
    driverScanState.addClassName("lbui-first-launch-scan-state");
    driverScanState.setVisible(false);
  }

  /** Shows the outcome of a driver rescan under step 1. */
  void showDriverScan(boolean driversFound) {
    driverScanState.setText(getTranslation(driversFound
        ? "firstlaunch.step1.scanState.available"
        : "firstlaunch.step1.scanState.missing"));
    driverScanState.setVisible(true);
  }

  private Component emptyState() {
    Div icon = new Div(VaadinIcon.DATABASE.create());
    icon.addClassName("lbui-first-launch-icon");
    icon.getElement().setAttribute("aria-hidden", "true");
    H2 heading = new H2(getTranslation("firstlaunch.empty.heading"));
    heading.setId("first-launch-heading");
    Paragraph description = new Paragraph(getTranslation("firstlaunch.empty.description"));
    description.addClassName("lbui-first-launch-description");
    Div emptyState = new Div(icon, heading, description);
    emptyState.addClassName("lbui-first-launch-empty");
    return emptyState;
  }

  private Component step(int number) {
    String prefix = "firstlaunch.step" + number + ".";
    Span badge = new Span(String.valueOf(number));
    badge.addClassName("lbui-first-launch-step-badge");
    String example = getTranslation(prefix + "example");
    Span code = new Span(example);
    code.setId("step-" + number + "-example");
    code.addClassNames("lbui-first-launch-example", "lbui-mono");
    Button copy = new Button(getTranslation("firstlaunch.copy"), event -> copy(example));
    copy.setId("step-" + number + "-copy");
    copy.addThemeVariants(ButtonVariant.AURA_TERTIARY);
    Div exampleRow = new Div(code, copy);
    exampleRow.addClassName("lbui-first-launch-example-row");

    Paragraph description = new Paragraph(getTranslation(prefix + "description"));
    description.addClassName("lbui-text-secondary");
    Div body = new Div(new H3(getTranslation(prefix + "title")), description, exampleRow);
    if (number == 1) {
      body.add(driverScanState);
    }
    body.addClassName("lbui-first-launch-step-body");
    Div card = new Div(badge, body);
    card.setId("step-" + number);
    card.addClassName("lbui-first-launch-step");
    return card;
  }

  private void copy(String text) {
    getUI().ifPresent(ui -> ui.getPage()
        .executeJs("return navigator.clipboard.writeText($0)", text)
        .then(ignored -> notify("firstlaunch.copied", NotificationVariant.SUCCESS),
            error -> notify("firstlaunch.copyFailed", NotificationVariant.WARNING)));
  }

  private void notify(String key, NotificationVariant variant) {
    Notification notification = new Notification(getTranslation(key), NOTIFICATION_DURATION_MS);
    notification.addThemeVariants(variant);
    notification.open();
  }
}
