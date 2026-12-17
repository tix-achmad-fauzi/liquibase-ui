package io.github.liquibaseui.app.view.authoring;

import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.badge.Badge;
import com.vaadin.flow.component.badge.BadgeVariant;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.router.HasDynamicTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.spring.security.AuthenticationContext;
import io.github.liquibaseui.app.layout.MainLayout;
import io.github.liquibaseui.app.navigation.NavigationRegistry;
import io.github.liquibaseui.app.service.ChangesetAuthoringService;
import io.github.liquibaseui.app.service.ChangesetAuthoringService.GeneratedChangeset;
import io.github.liquibaseui.app.service.ChangesetAuthoringService.OutputStatus;
import io.github.liquibaseui.app.service.ChangesetAuthoringService.StreamAuthoringRequest;
import io.github.liquibaseui.app.session.ProjectSession;
import io.github.liquibaseui.app.ui.BackgroundTasks;
import io.github.liquibaseui.app.ui.Panel;
import io.github.liquibaseui.app.view.authoring.MetadataStep.Metadata;
import io.github.liquibaseui.core.domain.project.LogicalDatabase;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import jakarta.annotation.security.PermitAll;
import java.nio.file.Path;

/** Changeset authoring (FR-18, docs/v11): metadata, then SQL; writes and wires one changeset, touches no database. */
@Route(value = "authoring", layout = MainLayout.class)
@PermitAll
public class AuthoringView extends VerticalLayout implements HasDynamicTitle {

  private final ProjectSession projectSession;
  private final BackgroundTasks backgroundTasks;
  private final ChangesetAuthoringService authoringService;
  private final Badge resultBadge = new Badge();
  private final Paragraph resultText = new Paragraph();
  private final MetadataStep metadataStep;
  private final Panel metadataPanel = new Panel();
  private final Panel sqlStep = new Panel();
  private final Paragraph targetText = new Paragraph();
  private final TextArea sql = new TextArea();
  private final TextArea rollbackSql = new TextArea();
  private final Button back = new Button();
  private final Button next = new Button();
  private final Button generate = new Button();
  private Metadata metadata;
  /** The logical database step 1 was accepted for; the changeset is written into its stream. */
  private LogicalDatabase target;
  private IdPreviewLoader previewLoader;

  public AuthoringView(
      ProjectSession projectSession,
      BackgroundTasks backgroundTasks,
      ChangesetAuthoringService authoringService,
      AuthenticationContext authenticationContext
  ) {
    this.projectSession = projectSession;
    this.backgroundTasks = backgroundTasks;
    this.authoringService = authoringService;
    setId("screen-authoring");
    resultBadge.setId("authoring-result");
    resultText.setId("authoring-result-text");
    metadataStep = new MetadataStep(authenticationContext.getPrincipalName().orElse(""), (stream, title) -> previewLoader.request(stream, title));
    previewLoader = new IdPreviewLoader(this, projectSession, backgroundTasks, authoringService, metadataStep::showPreview);
    configureSqlStep();
    configureButtons();
    metadataPanel.setTitle(getTranslation("authoring.step1"));
    metadataPanel.add(metadataStep);
    addClassName("lbui-page");
    setPadding(false);
    setSpacing(false);
    add(resultBadge, resultText, metadataPanel, sqlStep, new HorizontalLayout(back, next, generate));
    hideResult();
    showStep(false);
  }

  @Override
  protected void onAttach(AttachEvent attachEvent) {
    super.onAttach(attachEvent);
    refreshTarget();
  }

  @Override
  public String getPageTitle() {
    return getTranslation("shell.pageTitle", getTranslation(NavigationRegistry.byId("authoring").labelKey()));
  }

  private void configureSqlStep() {
    sqlStep.setId("authoring-step-sql");
    sqlStep.setTitle(getTranslation("authoring.step2"));
    targetText.setId("authoring-target");
    sql.setId("authoring-sql");
    sql.setLabel(getTranslation("authoring.sql"));
    sql.setErrorMessage(getTranslation("authoring.required"));
    sql.setRequiredIndicatorVisible(true);
    sql.setWidthFull();
    sql.setMinRows(10);
    rollbackSql.setId("authoring-rollback-sql");
    rollbackSql.setLabel(getTranslation("authoring.rollbackSql"));
    rollbackSql.setHelperText(getTranslation("authoring.rollbackSql.helper"));
    rollbackSql.setWidthFull();
    rollbackSql.setMinRows(6);    sqlStep.add(targetText, sql, rollbackSql);
  }

  private void configureButtons() {
    back.setId("authoring-back");
    back.setText(getTranslation("authoring.back"));
    back.addClickListener(event -> showMetadataStep());
    next.setId("authoring-next");
    next.setText(getTranslation("authoring.next"));
    next.addClassName("lbui-button--primary-outline");
    next.addClickListener(event -> checkMetadata());
    generate.setId("authoring-generate");
    generate.setText(getTranslation("authoring.generate"));
    generate.addThemeVariants(ButtonVariant.PRIMARY);
    generate.addClickListener(event -> generate());
  }

  private void checkMetadata() {
    hideResult();
    Path root = projectSession.root().orElse(null);
    LogicalDatabase database = projectSession.selectedLogicalDatabase().orElse(null);
    refreshTarget();
    Metadata entered = metadataStep.validated().orElse(null);
    if (root == null || database == null || entered == null) {
      return;
    }
    if (entered.fileName() == null) {
      // The name follows the generated id, which is unique within the stream; the service decides at Generate.
      acceptMetadata(entered, database);
      return;
    }
    setRunning(true);
    backgroundTasks.run(this,
        () -> authoringService.checkOutput(root, database, entered.stream(), entered.fileName(), entered.format()),
        status -> {
          setRunning(false);
          if (status == OutputStatus.AVAILABLE) {
            acceptMetadata(entered, database);
          } else {
            metadataStep.rejectFileName("authoring.fileName." + status.name());
          }
        }, () -> setRunning(false));
  }

  private void acceptMetadata(Metadata entered, LogicalDatabase database) {
    metadata = entered;
    target = database;
    targetText.setText(getTranslation("authoring.target", plannedFile(), masterFile()));
    showStep(true);
  }

  private void generate() {
    hideResult();
    Path root = projectSession.root().orElse(null);
    if (sql.getValue().trim().isEmpty()) {
      sql.setInvalid(true);
      return;
    }
    if (root == null || metadata == null || target == null) {
      return;
    }
    String plannedFile = plannedFile();
    StreamAuthoringRequest request = new StreamAuthoringRequest(root, target, metadata.stream(), metadata.title(),
        metadata.fileName(), metadata.format(), metadata.author(), metadata.comment(), sql.getValue(), rollbackSql.getValue());
    setRunning(true);
    backgroundTasks.run(this, () -> write(request), generated -> {
      setRunning(false);
      if (generated == null) {
        showResult(false, plannedFile);
        return;
      }
      showResult(true, displayPath(root, generated.file()), generated.changesetId(), displayPath(root, generated.master()));
      metadataStep.clearForNext();
      sql.clear();
      rollbackSql.clear();
      showMetadataStep();
    }, () -> setRunning(false));
  }

  /** The generated changeset, or {@code null} when Liquibase rejects it; every other failure becomes an error notification. */
  private GeneratedChangeset write(StreamAuthoringRequest request) {
    try {
      return authoringService.generateAndValidate(request);
    } catch (CoreException failure) {
      if (failure.getCode() == ErrorCode.CHANGELOG_INVALID) {
        return null;
      }
      throw failure;
    }
  }

  /** Re-reads the session: the top bar may have selected another logical database since the last visit. */
  private void refreshTarget() {
    metadataStep.show(projectSession.root().orElse(null), projectSession.selectedLogicalDatabase().orElse(null));
    next.setEnabled(metadataStep.isAvailable());
  }

  private void showMetadataStep() {
    metadata = null;
    target = null;
    showStep(false);
    refreshTarget();
  }

  private String plannedFile() {
    return metadataStep.folder(metadata) + metadataStep.fileName(metadata);
  }

  private String masterFile() {
    return metadata.stream().master(target).map(master -> master.toString().replace('\\', '/')).orElse("");
  }

  private static String displayPath(Path root, Path file) {
    return (file.startsWith(root) ? root.relativize(file) : file.getFileName()).toString().replace('\\', '/');
  }

  private void showStep(boolean sqlVisible) {
    metadataPanel.setVisible(!sqlVisible);
    next.setVisible(!sqlVisible);
    sqlStep.setVisible(sqlVisible);
    back.setVisible(sqlVisible);
    generate.setVisible(sqlVisible);
  }

  private void showResult(boolean valid, String... args) {
    String key = valid ? "authoring.result.valid" : "authoring.result.invalid";
    resultBadge.setText(getTranslation(key));
    resultBadge.removeThemeVariants(BadgeVariant.SUCCESS, BadgeVariant.ERROR);
    resultBadge.addThemeVariants(valid ? BadgeVariant.SUCCESS : BadgeVariant.ERROR);
    resultText.setText(getTranslation(key + "Text", (Object[]) args));
    resultBadge.setVisible(true);
    resultText.setVisible(true);
  }

  private void hideResult() {
    resultBadge.setVisible(false);
    resultText.setVisible(false);
  }
  private void setRunning(boolean running) {
    back.setEnabled(!running);
    generate.setEnabled(!running);
    next.setEnabled(!running && metadataStep.isAvailable());
  }
}
