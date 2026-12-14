package com.oracle.dev.jdbc.web;

import com.oracle.dev.jdbc.rag.RagAnswer;
import com.oracle.dev.jdbc.rag.RagService;
import com.oracle.dev.jdbc.scenario.OracleDatabaseError;
import com.oracle.dev.jdbc.scenario.OracleVectorStoreRegistry;
import com.oracle.dev.jdbc.scenario.OracleVectorStoreService;
import com.oracle.dev.jdbc.scenario.ScenarioBootstrapService;
import com.oracle.dev.jdbc.scenario.ScenarioCatalog;
import com.oracle.dev.jdbc.scenario.ScenarioDocument;
import com.oracle.dev.jdbc.scenario.ScenarioStatus;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class RagScenarioController {
  private static final Logger LOGGER = LoggerFactory.getLogger(RagScenarioController.class);
  private final ScenarioCatalog catalog;
  private final ScenarioBootstrapService bootstrap;
  private final OracleVectorStoreRegistry registry;
  private final OracleVectorStoreService stores;
  private final RagService rag;

  public RagScenarioController(ScenarioCatalog catalog, ScenarioBootstrapService bootstrap,
      OracleVectorStoreRegistry registry, OracleVectorStoreService stores, RagService rag) {
    this.catalog = catalog;
    this.bootstrap = bootstrap;
    this.registry = registry;
    this.stores = stores;
    this.rag = rag;
  }

  @GetMapping("/scenarios")
  public Map<String, List<?>> scenarios() {
    return Map.of("definitions", catalog.list(), "status", bootstrap.statuses(), "warnings", bootstrap.warnings());
  }

  @PostMapping("/scenarios/bootstrap")
  public List<ScenarioStatus> bootstrap(@RequestParam(defaultValue = "false") boolean recreate) {
    return bootstrap.bootstrap(recreate);
  }

  @GetMapping("/scenarios/{scenarioId}/store")
  public Map<String, Object> store(@PathVariable String scenarioId) {
    return registry.details(catalog.find(scenarioId));
  }

  @PostMapping("/scenarios/{scenarioId}/documents")
  @ResponseStatus(HttpStatus.CREATED)
  public Map<String, String> addDocument(@PathVariable String scenarioId, @RequestBody AddDocumentRequest request) {
    return Map.of("id", stores.add(catalog.find(scenarioId), request), "scenarioId", scenarioId);
  }

  @PostMapping("/scenarios/{scenarioId}/search")
  public List<ScenarioDocument> search(@PathVariable String scenarioId, @RequestBody SearchScenarioRequest request) {
    return stores.search(catalog.find(scenarioId), request);
  }

  @DeleteMapping("/scenarios/{scenarioId}/documents")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void deleteDocuments(@PathVariable String scenarioId, @RequestBody DeleteDocumentsRequest request) {
    if (request.ids() != null && !request.ids().isEmpty()) {
      if (request.category() != null && !request.category().isBlank()) {
        throw new IllegalArgumentException("Specify either ids or category, not both");
      }
      stores.deleteIds(catalog.find(scenarioId), request.ids());
    } else {
      stores.deleteCategory(catalog.find(scenarioId), request.category());
    }
  }

  @PostMapping("/rag/ask")
  public RagAnswer ask(@RequestBody AskRequest request) {
    return rag.answer(request);
  }

  @ExceptionHandler(IllegalArgumentException.class)
  @ResponseStatus(HttpStatus.BAD_REQUEST)
  public Map<String, String> badRequest(IllegalArgumentException exception) {
    LOGGER.warn("Request validation failed message={}", exception.getMessage());
    return Map.of("error", exception.getMessage());
  }

  @ExceptionHandler({ DataAccessException.class, IllegalStateException.class })
  @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
  public Map<String, String> databaseUnavailable(RuntimeException exception) {
    if (OracleDatabaseError.isVectorMemoryExhausted(exception)) {
      LOGGER.warn("Oracle Vector Pool unavailable: {}", OracleDatabaseError.VECTOR_MEMORY_GUIDANCE);
      return Map.of("error", OracleDatabaseError.VECTOR_MEMORY_GUIDANCE);
    }
    LOGGER.error("OracleVectorStore operation failed", exception);
    return Map.of("error", "The database operation could not be completed. Review the application console logs.");
  }

  public record DeleteDocumentsRequest(List<String> ids, String category) {
  }
}
