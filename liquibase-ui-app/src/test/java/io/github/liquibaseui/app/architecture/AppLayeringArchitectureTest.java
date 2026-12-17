package io.github.liquibaseui.app.architecture;

import static com.tngtech.archunit.base.DescribedPredicate.not;
import static org.assertj.core.api.Assertions.assertThat;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaAccess;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaCodeUnit;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.html.Div;
import io.github.liquibaseui.app.ui.BackgroundTasks;
import io.github.liquibaseui.app.service.ChangesetAuthoringService;
import io.github.liquibaseui.core.service.ConnectionService;
import io.github.liquibaseui.core.service.DriftDetectionService;
import io.github.liquibaseui.core.service.ExecutionService;
import io.github.liquibaseui.core.service.LockService;
import io.github.liquibaseui.core.service.OperationPlanner;
import io.github.liquibaseui.core.service.OverviewService;
import io.github.liquibaseui.core.service.PromotionGateService;
import io.github.liquibaseui.core.service.RollbackService;
import io.github.liquibaseui.core.service.SchemaToolsService;
import io.github.liquibaseui.core.service.StatusService;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Configuration;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RestController;

/**
 * Layering guardrails for v7 (Task 31, AC18, AC23; docs/v7/TECH.md §8, §16, §15 Task 31):
 * <ul>
 *   <li>the UI packages never reach Liquibase, JDBC, H2, the engine or the store;</li>
 *   <li>elsewhere in the app only {@code @Configuration} classes wire engine and store adapters;</li>
 *   <li>Vaadin components call engine-backed core services only from lambdas (the work handed to
 *   {@code BackgroundTasks}), never from constructors, {@code onAttach} or listener methods;</li>
 *   <li>there is no Spring MVC {@code @Controller}/{@code @RestController} in any module.</li>
 * </ul>
 */
class AppLayeringArchitectureTest {

  private static final String APP = "io.github.liquibaseui.app..";
  private static final String[] UI_PACKAGES = {
      "io.github.liquibaseui.app.view..",
      "io.github.liquibaseui.app.layout..",
      "io.github.liquibaseui.app.ui..",
      "io.github.liquibaseui.app.presentation..",
      "io.github.liquibaseui.app.navigation.."
  };
  private static final String[] INFRASTRUCTURE_PACKAGES = {
      "liquibase..",
      "java.sql..",
      "javax.sql..",
      "org.h2..",
      "io.github.liquibaseui.engine..",
      "io.github.liquibaseui.store.."
  };
  /** Known debt (decided 2026-12-12): validates authored changesets with the engine's inspector. */
  private static final Set<Class<?>> ALLOWED_INFRASTRUCTURE_USERS = Set.of(ChangesetAuthoringService.class);
  /** Core services that open database connections or run Liquibase (TECH §8). */
  private static final Set<Class<?>> ENGINE_BACKED_SERVICES = Set.of(
      ExecutionService.class, OperationPlanner.class, StatusService.class, OverviewService.class,
      LockService.class, RollbackService.class, PromotionGateService.class, SchemaToolsService.class,
      DriftDetectionService.class, ConnectionService.class);

  private static JavaClasses appClasses;
  private static JavaClasses allClasses;

  @BeforeAll
  static void importClasses() {
    ClassFileImporter importer = new ClassFileImporter().withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS);
    appClasses = importer.importPackages("io.github.liquibaseui.app");
    allClasses = importer.importPackages("io.github.liquibaseui");
  }

  @Test
  void uiPackages_doNotDependOnLiquibaseJdbcH2EngineOrStore() {
    ArchRule rule = noClasses().that().resideInAnyPackage(UI_PACKAGES)
        .should().dependOnClassesThat().resideInAnyPackage(INFRASTRUCTURE_PACKAGES)
        .because("screens call core services only; adapters are wired in app.config (AC23)");

    rule.check(appClasses);
  }

  @Test
  void onlyConfigurationClasses_wireEngineAndStoreAdapters() {
    ArchRule rule = noClasses().that().resideInAPackage(APP)
        .and().resideOutsideOfPackage("io.github.liquibaseui.app.config..")
        .and(not(configurationClass()))
        .and(not(allowedInfrastructureUser()))
        .should().dependOnClassesThat().resideInAnyPackage(INFRASTRUCTURE_PACKAGES)
        .because("engine and store adapters are wired only in configuration (CLAUDE.md §6.2)");

    rule.check(appClasses);
  }

  @Test
  void viewComponents_callEngineBackedServicesOnlyFromLambdas() {
    ArchRule rule = classes().that().resideInAPackage("io.github.liquibaseui.app.view..")
        .and().areAssignableTo(Component.class)
        .should(callEngineBackedServicesOnlyFromLambdas())
        .because("JDBC and Liquibase work runs through BackgroundTasks, never on the UI thread (AC18)");

    rule.check(appClasses);
  }

  @Test
  void noModule_declaresSpringMvcControllers() {
    ArchRule rule = noClasses()
        .should().beAnnotatedWith(Controller.class)
        .orShould().beMetaAnnotatedWith(Controller.class)
        .orShould().beAnnotatedWith(RestController.class)
        .because("the only HTTP surface is the Vaadin UI and /actuator/health (CLAUDE.md §6.1)");

    rule.check(allClasses);
  }

  @Test
  void lambdaRule_flagsADirectCall_andAcceptsBackgroundWork() {
    JavaClasses fixtures = new ClassFileImporter().importClasses(DirectCaller.class, BackgroundCaller.class);
    ArchCondition<JavaClass> condition = callEngineBackedServicesOnlyFromLambdas();

    assertThat(classes().should(condition).evaluate(fixtures.that(is(DirectCaller.class))).hasViolation())
        .as("constructor call").isTrue();
    assertThat(classes().should(condition).evaluate(fixtures.that(is(BackgroundCaller.class))).hasViolation())
        .as("call inside the BackgroundTasks lambda").isFalse();
  }

  @Test
  void importedClasses_coverEveryModuleOnTheClasspath() {
    assertThat(allClasses.contain("io.github.liquibaseui.core.service.ExecutionService")).isTrue();
    assertThat(allClasses.contain("io.github.liquibaseui.engine.runtime.LiquibaseConnectionRuntime")).isTrue();
    assertThat(allClasses.contain("io.github.liquibaseui.store.vault.EncryptedSecretStore")).isTrue();
    assertThat(appClasses.contain("io.github.liquibaseui.app.view.drift.DriftView")).isTrue();
  }

  /** Fixture: runs Liquibase work on the UI thread. */
  static final class DirectCaller extends Div {
    DirectCaller(DriftDetectionService service) {
      service.detect(null);
    }
  }

  /** Fixture: hands the same work to {@code BackgroundTasks}. */
  static final class BackgroundCaller extends Div {
    BackgroundCaller(DriftDetectionService service, BackgroundTasks backgroundTasks) {
      backgroundTasks.run(this, () -> service.detect(null), report -> { });
    }
  }

  private static DescribedPredicate<JavaClass> is(Class<?> type) {
    return DescribedPredicate.describe(type.getSimpleName(), value -> value.isEquivalentTo(type));
  }

  // ---- predicates and conditions --------------------------------------------------------------

  private static DescribedPredicate<JavaClass> configurationClass() {
    return DescribedPredicate.describe("are @Configuration classes",
        type -> type.isAnnotatedWith(Configuration.class)
            || type.getEnclosingClass().map(enclosing -> enclosing.isAnnotatedWith(Configuration.class)).orElse(false));
  }

  private static DescribedPredicate<JavaClass> allowedInfrastructureUser() {
    Set<String> names = ALLOWED_INFRASTRUCTURE_USERS.stream().map(Class::getName).collect(Collectors.toSet());
    return DescribedPredicate.describe("are allowlisted " + names,
        type -> names.contains(type.getName())
            || type.getEnclosingClass().map(enclosing -> names.contains(enclosing.getName())).orElse(false));
  }

  /**
   * Each call to (or method reference of) an engine-backed service must sit in a lambda body, or
   * in a private method of the same class whose every caller is a lambda body. ArchUnit reports a
   * lambda's accesses against its enclosing method and flags them with
   * {@link JavaAccess#isDeclaredInLambda()}.
   */
  private static ArchCondition<JavaClass> callEngineBackedServicesOnlyFromLambdas() {
    Set<String> services = ENGINE_BACKED_SERVICES.stream().map(Class::getName).collect(Collectors.toSet());
    return new ArchCondition<>("call engine-backed core services only from lambdas") {
      @Override
      public void check(JavaClass type, ConditionEvents events) {
        Stream.concat(type.getMethodCallsFromSelf().stream(), type.getMethodReferencesFromSelf().stream())
            .filter(access -> services.contains(access.getTargetOwner().getName()))
            .filter(access -> !offThread(access))
            .forEach(access -> events.add(SimpleConditionEvent.violated(access, access.getDescription())));
      }
    };
  }

  private static boolean offThread(JavaAccess<?> access) {
    if (access.isDeclaredInLambda()) {
      return true;
    }
    JavaCodeUnit origin = access.getOrigin();
    if (!origin.getModifiers().contains(JavaModifier.PRIVATE)) {
      return false;
    }
    Set<? extends JavaAccess<?>> callers = origin.getAccessesToSelf();
    return !callers.isEmpty() && callers.stream().allMatch(JavaAccess::isDeclaredInLambda);
  }
}
