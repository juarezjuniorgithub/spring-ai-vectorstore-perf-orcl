package com.oracle.dev.jdbc.scenario;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.oracle.dev.jdbc.web.AddDocumentRequest;
import com.oracle.dev.jdbc.web.SearchScenarioRequest;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.ai.vectorstore.oracle.OracleVectorStore;

class OracleVectorStoreServiceTest {
  private final OracleVectorStoreRegistry registry = mock(OracleVectorStoreRegistry.class);
  private final OracleVectorStore store = mock(OracleVectorStore.class);
  private final OracleVectorStoreService service = new OracleVectorStoreService(registry);

  @BeforeEach
  void setup() {
    when(registry.store(any(), anyBoolean())).thenReturn(store);
    when(registry.normalized()).thenReturn(true);
    when(store.similaritySearch(any(SearchRequest.class))).thenReturn(List.of());
  }

  @ParameterizedTest
  @EnumSource(VectorScenario.class)
  void everyRunnableScenarioDelegatesSearchAndAddToOracleVectorStore(VectorScenario scenario) {
    service.search(scenario, new SearchScenarioRequest("JDBC", null, null, null, null, null));
    verify(registry).store(scenario, false);
    ArgumentCaptor<SearchRequest> query = ArgumentCaptor.forClass(SearchRequest.class);
    verify(store).similaritySearch(query.capture());
    assertThat(query.getValue().getTopK()).isEqualTo(3);
    String id = service.add(scenario, new AddDocumentRequest("JDBC VECTOR", "test", null, Map.of("revision", 1)));
    assertThat(UUID.fromString(id)).isNotNull();
    verify(store).add(anyList());
  }

  @Test
  void combinesDslAndTextFiltersAndSelectsExactStore() {
    service.search(VectorScenario.HNSW_COSINE,
        new SearchScenarioRequest("JDBC", 5, "java", 0.3, "revision >= 1", true));
    verify(registry).store(VectorScenario.HNSW_COSINE, true);
    ArgumentCaptor<SearchRequest> request = ArgumentCaptor.forClass(SearchRequest.class);
    verify(store).similaritySearch(request.capture());
    assertThat(request.getValue().getSimilarityThreshold())
        .isEqualTo(OracleVectorStore.SIMILARITY_THRESHOLD_EXACT_MATCH);
    String filter = request.getValue().getFilterExpression().toString();
    assertThat(filter).contains("collection", "category", "revision");
  }

  @Test
  void mapsDocumentIdentityMetadataAndScore() {
    when(store.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(Document.builder().id("uuid").text("JDBC")
        .metadata(Map.of("category", "java", "distance", 0.2)).score(0.8).build()));
    ScenarioDocument result = service
        .search(VectorScenario.EXACT_COSINE, new SearchScenarioRequest("JDBC", 3, null, null, null, null)).getFirst();
    assertThat(result.id()).isEqualTo("uuid");
    assertThat(result.score()).isEqualTo(0.8);
    assertThat(result.distance()).isEqualTo(0.2);
    assertThat(result.category()).isEqualTo("java");
  }

  @Test
  void preservesOracleBinaryJsonFloatingPointMetadataAsNumbers() {
    oracle.sql.json.OracleJsonDouble number = mock(oracle.sql.json.OracleJsonDouble.class);
    when(number.getOracleJsonType()).thenReturn(oracle.sql.json.OracleJsonValue.OracleJsonType.DOUBLE);
    when(number.asJsonDouble()).thenReturn(number);
    when(number.doubleValue()).thenReturn(0.75);
    when(store.similaritySearch(any(SearchRequest.class)))
        .thenReturn(List.of(Document.builder().text("JDBC").metadata(Map.of("ratio", number)).score(0.8).build()));
    ScenarioDocument result = service
        .search(VectorScenario.EXACT_COSINE, new SearchScenarioRequest("JDBC", 3, null, null, null, null)).getFirst();
    assertThat(result.metadata().get("ratio")).isEqualTo(0.75);
  }

  @Test
  void thresholdOneStillFiltersTheProvidersExactSearchSentinel() {
    when(store.similaritySearch(any(SearchRequest.class)))
        .thenReturn(List.of(Document.builder().text("Not identical").score(0.9).build()));
    assertThat(
        service.search(VectorScenario.EXACT_COSINE, new SearchScenarioRequest("JDBC", 3, null, 1.0, null, false)))
        .isEmpty();
  }

  @Test
  void exactSearchUsesProviderSentinelAndAppliesRequestedScoreThreshold() {
    when(store.similaritySearch(any(SearchRequest.class)))
        .thenReturn(List.of(Document.builder().text("Low score").score(0.2).build(),
            Document.builder().text("High score").score(0.8).build()));
    List<ScenarioDocument> results = service.search(VectorScenario.IVF_COSINE,
        new SearchScenarioRequest("JDBC", 3, null, 0.3, null, true));
    assertThat(results).hasSize(1);
    assertThat(results.getFirst().content()).isEqualTo("High score");
    ArgumentCaptor<SearchRequest> request = ArgumentCaptor.forClass(SearchRequest.class);
    verify(store).similaritySearch(request.capture());
    assertThat(request.getValue().getSimilarityThreshold())
        .isEqualTo(OracleVectorStore.SIMILARITY_THRESHOLD_EXACT_MATCH);
  }

  @Test
  void rejectsInvalidInputsBeforeEmbedding() {
    for (SearchScenarioRequest request : List.of(new SearchScenarioRequest("", 3, null, null, null, false),
        new SearchScenarioRequest("JDBC", 101, null, null, null, false),
        new SearchScenarioRequest("JDBC", 3, null, -1.0, null, false),
        new SearchScenarioRequest("JDBC", 3, null, Double.NaN, null, false),
        new SearchScenarioRequest("JDBC", 3, null, null, "category ==", false))) {
      assertThatThrownBy(() -> service.search(VectorScenario.EXACT_COSINE, request))
          .isInstanceOf(IllegalArgumentException.class);
    }
    assertThatThrownBy(() -> service.search(VectorScenario.EXACT_MANHATTAN,
        new SearchScenarioRequest("JDBC", 3, null, 0.2, null, false))).isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(store);
  }

  @Test
  void rejectsUnsupportedMetadataWithoutSilentlyLosingIt() {
    assertThatThrownBy(() -> service.add(VectorScenario.EXACT_COSINE,
        new AddDocumentRequest("JDBC", "test", null, Map.of("nested", Map.of("a", 1)))))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(store);
  }

  @Test
  void deletesThroughBothOracleVectorStoreOverloadsAndGuardsEmptyFilters() {
    String id = UUID.randomUUID().toString();
    service.deleteIds(VectorScenario.EXACT_COSINE, List.of(id));
    verify(store).delete(List.of(id));
    service.deleteCategory(VectorScenario.EXACT_COSINE, "temporary");
    ArgumentCaptor<Filter.Expression> filter = ArgumentCaptor.forClass(Filter.Expression.class);
    verify(store).delete(filter.capture());
    assertThat(filter.getValue().toString()).contains("collection", "category", "temporary");
    assertThatThrownBy(() -> service.deleteCategory(VectorScenario.EXACT_COSINE, ""))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> service.deleteIds(VectorScenario.EXACT_COSINE, List.of("invalid")))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
