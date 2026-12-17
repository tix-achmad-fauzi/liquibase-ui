package io.github.liquibaseui.app.navigation;

import com.vaadin.flow.component.Component;
import io.github.liquibaseui.core.domain.user.Role;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * One navigable screen inside {@code MainLayout} (docs/v7/TECH.md §7.2).
 *
 * @param id stable key, also the base of the i18n keys and component ids
 * @param labelKey i18n key of the sidebar label and page title
 * @param subtitleKey i18n key of the page-header subtitle
 * @param viewClass the {@code @Route} view
 * @param requiredRole empty = any authenticated user; the view's security annotation must agree
 * @param projectScoped whether the screen needs an open project (rerouted by Task 14's guard)
 * @param mockupRef path under {@code docs/mockups/}, when a mockup exists
 */
public record NavDestination(
    String id,
    NavGroup group,
    NavPlacement placement,
    String labelKey,
    String subtitleKey,
    Class<? extends Component> viewClass,
    Optional<Role> requiredRole,
    boolean projectScoped,
    Optional<String> mockupRef
) {

  private static final Pattern ID = Pattern.compile("[a-z][a-z0-9-]*");

  public NavDestination {
    Objects.requireNonNull(id, "id is required");
    if (!ID.matcher(id).matches()) {
      throw new IllegalArgumentException("id must be lower-case kebab: " + id);
    }
    Objects.requireNonNull(group, "group is required");
    Objects.requireNonNull(placement, "placement is required");
    labelKey = requireText(labelKey, "labelKey");
    subtitleKey = requireText(subtitleKey, "subtitleKey");
    Objects.requireNonNull(viewClass, "viewClass is required");
    requiredRole = Objects.requireNonNullElse(requiredRole, Optional.empty());
    mockupRef = Objects.requireNonNullElse(mockupRef, Optional.empty());
  }

  /** Whether a user holding {@code roles} may open this screen. */
  public boolean visibleTo(Set<Role> roles) {
    Objects.requireNonNull(roles, "roles are required");
    return requiredRole.map(roles::contains).orElse(true);
  }

  private static String requireText(String value, String field) {
    Objects.requireNonNull(value, field + " is required");
    if (value.isBlank()) {
      throw new IllegalArgumentException(field + " must not be blank");
    }
    return value.trim();
  }
}
