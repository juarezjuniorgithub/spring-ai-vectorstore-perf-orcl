package com.oracle.dev.jdbc.scenario;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.oracle.dev.jdbc.config.RagScenarioProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.oracle.OracleVectorStore;
import org.springframework.ai.vectorstore.oracle.autoconfigure.OracleVectorStoreProperties;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;

class OracleVectorStoreRegistryTest {
  @Test
  void recreationDropsOnlyTheSevenConfiguredScenarioTables() {
    JdbcTemplate jdbc = mock(JdbcTemplate.class);
    EmbeddingModel embeddings = mock(EmbeddingModel.class);
    OracleVectorStoreProperties properties = new OracleVectorStoreProperties();
    properties.setTableName("OVS_IVF_COSINE");
    properties.setInitializeSchema(true);
    OracleVectorStore baseline = OracleVectorStore.builder(jdbc, embeddings).tableName("OVS_IVF_COSINE").build();
    OracleVectorStoreRegistry registry = new OracleVectorStoreRegistry(jdbc, embeddings, properties,
        new RagScenarioProperties(), baseline);
    when(jdbc.queryForObject(anyString(), eq(Integer.class), anyString())).thenReturn(1);

    assertThat(registry.dropScenarioTables()).isEqualTo(7);

    for (VectorScenario scenario : VectorScenario.values()) {
      verify(jdbc).execute("DROP TABLE " + registry.tableName(scenario) + " PURGE");
    }
    verify(jdbc, times(7)).execute(anyString());
  }

  @Test
  void recreationRequiresSchemaInitializationBeforeDroppingAnyTable() {
    JdbcTemplate jdbc = mock(JdbcTemplate.class);
    EmbeddingModel embeddings = mock(EmbeddingModel.class);
    OracleVectorStoreProperties properties = new OracleVectorStoreProperties();
    properties.setTableName("OVS_IVF_COSINE");
    properties.setInitializeSchema(false);
    OracleVectorStore baseline = OracleVectorStore.builder(jdbc, embeddings).tableName("OVS_IVF_COSINE").build();
    OracleVectorStoreRegistry registry = new OracleVectorStoreRegistry(jdbc, embeddings, properties,
        new RagScenarioProperties(), baseline);

    assertThatThrownBy(registry::dropScenarioTables).isInstanceOf(IllegalStateException.class);
    verifyNoInteractions(jdbc);
  }

  @ParameterizedTest
  @EnumSource(VectorScenario.class)
  void buildsRealOracleVectorStoresWithScenarioMetricAndExactComparison(VectorScenario scenario) {
    JdbcTemplate jdbc = mock(JdbcTemplate.class);
    EmbeddingModel embeddings = mock(EmbeddingModel.class);
    OracleVectorStoreProperties properties = new OracleVectorStoreProperties();
    properties.setTableName("SPRING_AI_VECTORS");
    properties.setDimensions(1536);
    properties.setForcedNormalization(true);
    properties.setSearchAccuracy(95);
    OracleVectorStore baseline = OracleVectorStore.builder(jdbc, embeddings).tableName("SPRING_AI_VECTORS")
        .dimensions(1536).forcedNormalization(true).searchAccuracy(95).build();
    OracleVectorStoreRegistry registry = new OracleVectorStoreRegistry(jdbc, embeddings, properties,
        new RagScenarioProperties(), baseline);
    OracleVectorStore configured = registry.store(scenario, false);
    assertThat(configured).isExactlyInstanceOf(OracleVectorStore.class);
    assertThat(ReflectionTestUtils.getField(configured, "distanceType").toString()).isEqualTo(scenario.metric().name());
    assertThat(ReflectionTestUtils.getField(registry.store(scenario, true), "searchAccuracy")).isEqualTo(-1);
    assertThat(configured.getTableName()).isEqualTo(registry.store(scenario, true).getTableName());
    assertThat(configured.<JdbcTemplate>getNativeClient()).contains(jdbc);
    verifyNoInteractions(jdbc, embeddings);
  }
}
