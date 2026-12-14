package com.oracle.dev.jdbc.scenario;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.ai.vectorstore.oracle.OracleVectorStore;
import org.springframework.ai.vectorstore.oracle.OracleVectorStore.OracleVectorStoreDistanceType;
import org.springframework.stereotype.Service;

import com.oracle.dev.jdbc.web.AddDocumentRequest;
import com.oracle.dev.jdbc.web.SearchScenarioRequest;

import oracle.sql.json.OracleJsonValue;

@Service
public class OracleVectorStoreService {

  public static final String COLLECTION = "oracle-vectorstore-rag";
  private static final Logger LOGGER = LoggerFactory.getLogger(OracleVectorStoreService.class);
  private final OracleVectorStoreRegistry registry;

  public OracleVectorStoreService(OracleVectorStoreRegistry registry) {
    this.registry = registry;
  }

  public List<ScenarioDocument> search(VectorScenario scenario, SearchScenarioRequest request) {
    if (request.query() == null || request.query().isBlank() || request.query().length() > 16000) {
      throw new IllegalArgumentException("query is required and must contain at most 16000 characters");
    }
    int topK = request.topK() == null || request.topK() == 0 ? 3 : request.topK();
    if (topK < 1 || topK > 100) {
      throw new IllegalArgumentException("topK must be between 1 and 100");
    }
    double threshold = request.similarityThreshold() == null ? 0 : request.similarityThreshold();
    if (!Double.isFinite(threshold) || threshold < 0 || threshold > 1) {
      throw new IllegalArgumentException("similarityThreshold must be between 0 and 1");
    }
    if (threshold > 0 && (!registry.normalized() || (scenario.metric() != OracleVectorStoreDistanceType.COSINE
        && scenario.metric() != OracleVectorStoreDistanceType.DOT))) {
      throw new IllegalArgumentException("Similarity thresholds require normalized COSINE or DOT vectors");
    }
    Filter.Expression filter = collectionFilter();
    FilterExpressionBuilder b = new FilterExpressionBuilder();
    if (request.category() != null && !request.category().isBlank()) {
      filter = new Filter.Expression(Filter.ExpressionType.AND, filter, b.eq("category", request.category()).build());
    }
    if (request.filterExpression() != null && !request.filterExpression().isBlank()) {
      if (request.filterExpression().length() > 2000) {
        throw new IllegalArgumentException("filterExpression must contain at most 2000 characters");
      }
      try {
        Filter.Expression parsed = SearchRequest.builder().filterExpression(request.filterExpression()).build()
            .getFilterExpression();
        filter = new Filter.Expression(Filter.ExpressionType.AND, filter, parsed);
      } catch (RuntimeException exception) {
        throw new IllegalArgumentException("Invalid Spring AI metadata filter expression");
      }
    }
    boolean exact = Boolean.TRUE.equals(request.exact());
    // The provider emits FETCH EXACT only for its 1.0 sentinel. Its
    // searchAccuracy=-1 path can still use an approximate index.
    double providerThreshold = exact ? OracleVectorStore.SIMILARITY_THRESHOLD_EXACT_MATCH : threshold;
    SearchRequest search = SearchRequest.builder().query(request.query()).topK(topK)
        .similarityThreshold(providerThreshold).filterExpression(filter).build();
    long start = System.nanoTime();
    List<Document> found = registry.store(scenario, exact).similaritySearch(search);
    // The provider treats threshold=1 as an exact-search sentinel, not as
    // a score predicate. Apply the requested threshold after exact search.
    List<ScenarioDocument> results = found.stream()
        .filter(document -> threshold == 0 || (document.getScore() != null && document.getScore() >= threshold))
        .map(this::result).toList();
    LOGGER.info(
        "OracleVectorStore similaritySearch scenario={} metric={} exact={} topK={} threshold={} results={} durationMs={}",
        scenario.id(), scenario.metric(), exact, topK, threshold, results.size(),
        (System.nanoTime() - start) / 1_000_000);
    return results;
  }

  public String add(VectorScenario scenario, AddDocumentRequest request) {
    if (request.content() == null || request.content().isBlank() || request.content().length() > 16000) {
      throw new IllegalArgumentException("content is required and must contain at most 16000 characters");
    }
    if (request.category() == null || request.category().isBlank() || request.category().length() > 64) {
      throw new IllegalArgumentException("category is required and must contain at most 64 characters");
    }
    String id = request.id() == null || request.id().isBlank() ? UUID.randomUUID().toString() : validId(request.id());
    Map<String, Object> metadata = metadata(request.metadata());
    metadata.put("category", request.category());
    metadata.put("collection", COLLECTION);
    addDocuments(scenario, List.of(Document.builder().id(id).text(request.content()).metadata(metadata).build()));
    return id;
  }

  // The 2.1.0 store reuses a mutable JSON encoding buffer; serialize application
  // writes.
  public synchronized void addDocuments(VectorScenario scenario, List<Document> documents) {
    if (!documents.isEmpty()) {
      registry.store(scenario, false).add(documents);
      LOGGER.info("OracleVectorStore add scenario={} documentCount={}", scenario.id(), documents.size());
    }
  }

  public synchronized void deleteIds(VectorScenario scenario, List<String> ids) {
    if (ids == null || ids.isEmpty() || ids.size() > 100) {
      throw new IllegalArgumentException("ids must contain between 1 and 100 document UUIDs");
    }
    registry.store(scenario, false).delete(ids.stream().map(this::validId).toList());
    LOGGER.info("OracleVectorStore delete by IDs scenario={} count={}", scenario.id(), ids.size());
  }

  public synchronized void deleteCategory(VectorScenario scenario, String category) {
    if (category == null || category.isBlank() || category.length() > 64) {
      throw new IllegalArgumentException("A nonblank category of at most 64 characters is required for deletion");
    }
    FilterExpressionBuilder b = new FilterExpressionBuilder();
    registry.store(scenario, false).delete(
        new Filter.Expression(Filter.ExpressionType.AND, collectionFilter(), b.eq("category", category).build()));
    LOGGER.info("OracleVectorStore delete by metadata scenario={}", scenario.id());
  }

  private Filter.Expression collectionFilter() {
    return new FilterExpressionBuilder().eq("collection", COLLECTION).build();
  }

  private String validId(String id) {
    if (id == null || !id.matches("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")) {
      throw new IllegalArgumentException("Document id must be a UUID");
    }
    return UUID.fromString(id).toString();
  }

  private Map<String, Object> metadata(Map<String, Object> input) {
    Map<String, Object> result = new HashMap<>();
    if (input == null) {
      return result;
    }
    if (input.size() > 32) {
      throw new IllegalArgumentException("metadata supports at most 32 scalar fields");
    }
    input.forEach((key, value) -> {
      if (!key.matches("[A-Za-z][A-Za-z0-9_]{0,63}") || key.equals("distance")) {
        throw new IllegalArgumentException("Metadata keys must be simple identifiers; distance is reserved");
      }
      if (!(value instanceof String || value instanceof Integer || value instanceof Boolean || value instanceof Double
          || value instanceof Float)) {
        throw new IllegalArgumentException("Metadata values must be strings, booleans, 32-bit integers or decimals");
      }
      if ((value instanceof String text && text.length() > 2000)
          || (value instanceof Number number && !Double.isFinite(number.doubleValue()))) {
        throw new IllegalArgumentException("Metadata value exceeds the supported range");
      }
      result.put(key, value);
    });
    return result;
  }

  private ScenarioDocument result(Document document) {
    Map<String, Object> metadata = new HashMap<>();
    document.getMetadata().forEach((key, value) -> metadata.put(key, plainValue(value)));
    Object distance = metadata.get("distance");
    double numericDistance = distance instanceof Number number ? number.doubleValue()
        : document.getScore() == null ? 0 : 1 - document.getScore();
    return new ScenarioDocument(document.getId(), document.getText(),
        String.valueOf(metadata.getOrDefault("category", "")), numericDistance, document.getScore(), metadata);
  }

  private Object plainValue(Object value) {
    if (value instanceof OracleJsonValue json) {
      return switch (json.getOracleJsonType()) {
      case STRING -> json.asJsonString().getString();
      case DECIMAL -> json.asJsonDecimal().bigDecimalValue();
      case DOUBLE -> json.asJsonDouble().doubleValue();
      case FLOAT -> json.asJsonFloat().floatValue();
      case TRUE -> true;
      case FALSE -> false;
      case NULL -> null;
      default -> json.toString();
      };
    }
    return value;
  }
}
