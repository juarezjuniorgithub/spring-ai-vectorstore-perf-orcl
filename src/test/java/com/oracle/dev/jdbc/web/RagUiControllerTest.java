package com.oracle.dev.jdbc.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.oracle.dev.jdbc.scenario.ScenarioCatalog;
import java.io.IOException;
import java.util.Collection;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.ui.ExtendedModelMap;

class RagUiControllerTest {

  @Test
  void dashboardAddsScenarioDefinitionsAndReturnsIndexView() {
    RagUiController controller = new RagUiController(new ScenarioCatalog());
    ExtendedModelMap model = new ExtendedModelMap();

    String viewName = controller.dashboard(model);

    assertThat(viewName).isEqualTo("index");
    assertThat((Collection<?>) model.get("definitions")).hasSize(7);
    assertThat((Collection<?>) model.get("pages")).hasSize(4);
    assertThat(model.get("activePage")).isEqualTo("bootstrap");
  }

  @Test
  void rootRedirectsToCanonicalUiRoute() {
    RagUiController controller = new RagUiController(new ScenarioCatalog());

    assertThat(controller.root()).isEqualTo("redirect:/ui");
  }

  @Test
  void pageAddsActivePageAndReturnsIndexView() {
    RagUiController controller = new RagUiController(new ScenarioCatalog());
    ExtendedModelMap model = new ExtendedModelMap();

    String viewName = controller.page("search", model);

    assertThat(viewName).isEqualTo("index");
    assertThat(model.get("activePage")).isEqualTo("search");
    assertThat(model.get("pageTitle")).isEqualTo("Search metrics");
  }

  @Test
  void unknownPageRedirectsToBootstrap() {
    RagUiController controller = new RagUiController(new ScenarioCatalog());
    ExtendedModelMap model = new ExtendedModelMap();

    String viewName = controller.page("hybrid", model);

    assertThat(viewName).isEqualTo("redirect:/ui/bootstrap");
  }

  @Test
  void workflowShortcutsUseButtonControls() throws IOException {
    String template = new String(new ClassPathResource("templates/index.html").getContentAsByteArray());

    assertThat(template).contains("workflow-tab-button");
    assertThat(template).contains("class=\"button workflow-tab-button\"");
    assertThat(template).contains("' primary active' : ' secondary'");
    assertThat(template).contains("<form th:each=\"page : ${pages}\"");
    assertThat(template).doesNotContain("class=\"workflow-tabs\" aria-label=\"Workflow shortcuts\">\r\n          <a");
  }

  @Test
  void uiAssetsKeepWorkflowActionsInOneRowWithVisibleFeedback() throws IOException {
    String template = new String(new ClassPathResource("templates/index.html").getContentAsByteArray());
    String stylesheet = new String(new ClassPathResource("static/css/redwood-rag.css").getContentAsByteArray());
    String script = new String(new ClassPathResource("static/js/rag-ui.js").getContentAsByteArray());

    assertThat(template).contains("data-operation");
    assertThat(template).contains("database-warning");
    assertThat(stylesheet).contains("flex-wrap: nowrap;");
    assertThat(stylesheet).contains(".button.is-busy");
    assertThat(stylesheet).contains(".button.is-complete");
    assertThat(script).contains("button[data-operation]");
    assertThat(script).contains("setButtonFeedback");
    assertThat(script).contains("renderWarnings");
  }

  @Test
  void guiUsesOracleAiDatabase26aiLabels() throws IOException {
    String template = new String(new ClassPathResource("templates/index.html").getContentAsByteArray());

    assertThat(template).doesNotContain("Concepts and limits", "Binary and hybrid search", "HTTP 422");
    assertThat(template).contains("Oracle AI Database 26ai");
    assertThat(template).contains("oracle-db-26ai-java");
    assertThat(template).doesNotContain("Oracle Database 23ai");
    assertThat(template).doesNotContain("oracle-db-23ai-java");
  }
}
