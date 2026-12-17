package io.github.liquibaseui.app.ui;

import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.badge.Badge;
import com.vaadin.flow.component.badge.BadgeVariant;
import com.vaadin.flow.component.icon.VaadinIcon;

/** The filled "protected environment" badge above the preview; hidden for unprotected targets. */
class ProtectedBadge extends Composite<Badge> {

  ProtectedBadge() {
    getContent().setId("preview-protected");
    getContent().setText(getTranslation("preview.protectedBanner"));
    getContent().setIcon(VaadinIcon.LOCK.create());
    getContent().addThemeVariants(BadgeVariant.ERROR, BadgeVariant.FILLED);
    getContent().setVisible(false);
  }
}
