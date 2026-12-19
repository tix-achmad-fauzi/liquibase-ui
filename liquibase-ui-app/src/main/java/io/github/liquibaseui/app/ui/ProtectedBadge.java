package io.github.liquibaseui.app.ui;

import com.vaadin.flow.component.Composite;

/**
 * The tinted "Protected environment" pill in the SQL preview heading; hidden for unprotected
 * targets. It has no lock icon and is not filled.
 */
class ProtectedBadge extends Composite<Pill> {

  ProtectedBadge() {
    getContent().setId("preview-protected");
    getContent().setText(getTranslation("preview.protectedBanner"));
    getContent().setKind(Pill.Kind.ERROR);
    getContent().setVisible(false);
  }

  @Override
  protected Pill initContent() {
    return new Pill("", Pill.Kind.ERROR);
  }
}
