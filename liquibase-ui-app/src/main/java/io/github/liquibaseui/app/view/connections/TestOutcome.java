package io.github.liquibaseui.app.view.connections;

import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import io.github.liquibaseui.app.ui.Banner;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.core.port.ConnectionTester.ConnectionTestResult;

/**
 * The outcome of the last connection test as a banner: success, DRIVER_MISSING (warning) or another
 * error. It shows the translated error code and its mono name, never the raw driver message.
 */
class TestOutcome extends Composite<Div> {

  TestOutcome() {
    getContent().setId("connection-test-result");
  }

  void show(ConnectionTestResult result) {
    clear();
    Banner banner;
    if (result.success()) {
      banner = new Banner(Banner.Kind.INFO, getTranslation("connections.test.success"));
    } else {
      ErrorCode code = result.errorCodeOptional().orElse(ErrorCode.UNEXPECTED_ENGINE_ERROR);
      banner = new Banner(code == ErrorCode.DRIVER_MISSING ? Banner.Kind.WARNING : Banner.Kind.ERROR,
          getTranslation("error." + code.name()));
      Span codeName = new Span(code.name());
      codeName.addClassName("lbui-mono");
      banner.add(codeName);
    }
    banner.getElement().setAttribute("id", "connection-test-banner");
    getContent().add(banner);
  }

  void clear() {
    getContent().removeAll();
  }
}
