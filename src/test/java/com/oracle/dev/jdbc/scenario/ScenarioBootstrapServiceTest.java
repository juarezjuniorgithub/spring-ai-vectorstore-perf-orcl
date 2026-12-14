package com.oracle.dev.jdbc.scenario;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.oracle.dev.jdbc.config.RagScenarioProperties;
import java.sql.SQLException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.document.Document;
import org.springframework.core.io.ClassPathResource;

class ScenarioBootstrapServiceTest {
  @Test
  void recreateDropsScenarioTablesAndPreservesMetadataWithStableIdsForRetry() {
    OracleVectorStoreRegistry registry = mock(OracleVectorStoreRegistry.class);
    OracleVectorStoreService stores = mock(OracleVectorStoreService.class);
    RagScenarioProperties properties = new RagScenarioProperties();
    properties.setPdfMaxChunks(2);
    when(registry.documentIds(any())).thenReturn(Set.of());
    doThrow(new IllegalStateException(new SQLException("Vector memory unavailable", "99999", 51962))).when(registry)
        .initializeIndex(VectorScenario.HNSW_COSINE);
    ScenarioBootstrapService bootstrap = new ScenarioBootstrapService(registry, stores, properties,
        new ClassPathResource("pdf/Whats-in-OracleDB23ai-for-Java-Developers.pdf"));

    bootstrap.bootstrap(true);
    verify(registry).dropScenarioTables();
    assertThat(bootstrap.warnings()).containsExactly(OracleDatabaseError.VECTOR_MEMORY_GUIDANCE);
    @SuppressWarnings("unchecked")
    ArgumentCaptor<List<Document>> batches = ArgumentCaptor.forClass(List.class);
    verify(stores, times(7)).addDocuments(any(), batches.capture());
    List<Document> documents = batches.getAllValues().getFirst();
    assertThat(documents).hasSize(2);
    assertThat(documents.getFirst().getMetadata()).containsEntry("category", "oracle-db-26ai-java")
        .containsEntry("collection", OracleVectorStoreService.COLLECTION).containsKeys("source", "chunk");
    Set<String> ids = new HashSet<>();
    for (Document document : documents) {
      ids.add(document.getId());
    }

    clearInvocations(stores);
    when(registry.documentIds(any())).thenReturn(ids);
    bootstrap.bootstrap(false);
    verify(registry).dropScenarioTables();
    verify(stores, times(7)).addDocuments(any(), eq(List.of()));
  }

  @Test
  void invalidPdfLimitFailsBeforeAnyReset() {
    OracleVectorStoreRegistry registry = mock(OracleVectorStoreRegistry.class);
    OracleVectorStoreService stores = mock(OracleVectorStoreService.class);
    RagScenarioProperties properties = new RagScenarioProperties();
    properties.setPdfMaxChunks(0);
    ScenarioBootstrapService bootstrap = new ScenarioBootstrapService(registry, stores, properties,
        new ClassPathResource("pdf/Whats-in-OracleDB23ai-for-Java-Developers.pdf"));
    assertThatThrownBy(() -> bootstrap.bootstrap(true)).isInstanceOf(IllegalStateException.class);
    verifyNoInteractions(stores, registry);
  }
}
