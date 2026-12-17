package io.github.liquibaseui.app.ui;

import com.vaadin.flow.component.badge.Badge;
import com.vaadin.flow.component.badge.BadgeVariant;
import com.vaadin.flow.component.icon.VaadinIcon;
import io.github.liquibaseui.core.domain.changelog.ChangesetState;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * A changeset state chip (docs/v7/TECH.md §11.2): one Aura {@link Badge} theme variant and icon per
 * {@link ChangesetState}, plus {@link Kind#UNAVAILABLE} for an environment that could not be read.
 * The label is the translated {@code chip.state.<KIND>}. The variants keep the meaning; the tinted
 * colors of the design come from the {@code lbui-chip[data-state]} rules in liquibase-ui.css, so no
 * inline styles are needed.
 */
public class StatusChip extends Badge {

  /** What the chip shows; one per {@link ChangesetState}, plus {@code UNAVAILABLE}. */
  public enum Kind {
    DEPLOYED(VaadinIcon.CHECK, BadgeVariant.SUCCESS),
    PENDING(VaadinIcon.CLOCK),
    NOT_DEPLOYED(VaadinIcon.CIRCLE_THIN),
    FAILED(VaadinIcon.CLOSE, BadgeVariant.ERROR),
    CHECKSUM_DRIFT(VaadinIcon.WARNING, BadgeVariant.WARNING),
    BLOCKED_BY_GATE(VaadinIcon.BAN),
    UNAVAILABLE(VaadinIcon.UNLINK);

    private final VaadinIcon icon;
    private final List<BadgeVariant> variants;

    Kind(VaadinIcon icon, BadgeVariant... variants) {
      this.icon = icon;
      this.variants = List.of(variants);
    }

    public List<BadgeVariant> variants() {
      return variants;
    }

    public String labelKey() {
      return "chip.state." + name();
    }

    /** The kind for a {@link ChangesetState} name (as the core matrix reports it); unknown = UNAVAILABLE. */
    public static Kind fromState(String state) {
      if (state == null) {
        return UNAVAILABLE;
      }
      try {
        return valueOf(state.trim().toUpperCase(Locale.ROOT));
      } catch (IllegalArgumentException unknown) {
        return UNAVAILABLE;
      }
    }
  }

  private final Kind kind;

  public StatusChip(Kind kind) {
    this.kind = Objects.requireNonNull(kind, "kind is required");
    setText(getTranslation(kind.labelKey()));
    setIcon(kind.icon.create());
    addThemeVariants(kind.variants.toArray(BadgeVariant[]::new));
    addClassName("lbui-chip");
    getElement().setAttribute("data-state", kind.name());
  }

  public Kind kind() {
    return kind;
  }
}
