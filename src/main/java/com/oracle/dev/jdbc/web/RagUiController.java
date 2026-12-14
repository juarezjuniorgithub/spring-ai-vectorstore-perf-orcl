package com.oracle.dev.jdbc.web;

import com.oracle.dev.jdbc.scenario.ScenarioCatalog;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@Controller
public class RagUiController {

  private static final Logger LOGGER = LoggerFactory.getLogger(RagUiController.class);

  private static final List<UiPage> PAGES = List.of(
      new UiPage("bootstrap", "Step 1", "Bootstrap and status",
          "Create or reset the scenario tables, ingest the PDF, and inspect database readiness."),
      new UiPage("search", "Step 2", "Search metrics",
          "Compare OracleVectorStore semantic search, metadata filters, distance metrics and index strategies."),
      new UiPage("documents", "Step 3", "Add documents",
          "Insert custom documents into a selected scenario and refresh the status after each operation."),
      new UiPage("rag", "Step 4", "Ask with RAG",
          "Retrieve PDF chunks from Oracle AI Vector Search and generate a grounded chat answer."));

  private final ScenarioCatalog catalog;

  public RagUiController(ScenarioCatalog catalog) {
    this.catalog = catalog;
  }

  @GetMapping("/")
  public String root() {
    LOGGER.info("GUI root requested; redirecting to canonical UI route");
    return "redirect:/ui";
  }

  @GetMapping({ "/ui", "/ui/bootstrap" })
  public String dashboard(Model model) {
    LOGGER.info("GUI workflow page selected page=bootstrap");
    addPageModel(model, "bootstrap");
    return "index";
  }

  @GetMapping("/ui/{page}")
  public String page(@PathVariable String page, Model model) {
    if (PAGES.stream().noneMatch(candidate -> candidate.id().equals(page))) {
      LOGGER.warn("Unknown GUI workflow page requested page={}; redirecting to bootstrap", page);
      return "redirect:/ui/bootstrap";
    }
    LOGGER.info("GUI workflow page selected page={}", page);
    addPageModel(model, page);
    return "index";
  }

  private void addPageModel(Model model, String activePage) {
    UiPage page = PAGES.stream().filter(candidate -> candidate.id().equals(activePage)).findFirst()
        .orElse(PAGES.getFirst());
    model.addAttribute("definitions", catalog.list());
    model.addAttribute("pages", PAGES);
    model.addAttribute("activePage", activePage);
    model.addAttribute("pageTitle", page.title());
    model.addAttribute("pageStep", page.step());
    model.addAttribute("pageLead", page.lead());
  }

  record UiPage(String id, String step, String title, String lead) {
  }
}
