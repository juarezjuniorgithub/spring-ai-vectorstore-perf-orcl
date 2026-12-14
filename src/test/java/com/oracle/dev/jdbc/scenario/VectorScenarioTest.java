package com.oracle.dev.jdbc.scenario;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.EnumSet;
import org.junit.jupiter.api.Test;
import org.springframework.ai.vectorstore.oracle.OracleVectorStore.OracleVectorStoreDistanceType;
import org.springframework.ai.vectorstore.oracle.OracleVectorStore.OracleVectorStoreIndexType;

class VectorScenarioTest {

  @Test
  void catalogCoversEverySupportedDistanceMetricAndIndexStrategy() {
    EnumSet<OracleVectorStoreDistanceType> metrics = EnumSet.noneOf(OracleVectorStoreDistanceType.class);
    EnumSet<OracleVectorStoreIndexType> indexes = EnumSet.noneOf(OracleVectorStoreIndexType.class);
    for (VectorScenario scenario : VectorScenario.values()) {
      metrics.add(scenario.metric());
      indexes.add(scenario.indexStrategy());
    }
    assertThat(metrics).contains(OracleVectorStoreDistanceType.COSINE, OracleVectorStoreDistanceType.DOT,
        OracleVectorStoreDistanceType.EUCLIDEAN, OracleVectorStoreDistanceType.EUCLIDEAN_SQUARED,
        OracleVectorStoreDistanceType.MANHATTAN);
    assertThat(indexes).contains(OracleVectorStoreIndexType.NONE, OracleVectorStoreIndexType.HNSW,
        OracleVectorStoreIndexType.IVF);
  }

  @Test
  void catalogOnlyResolvesKnownScenarioIdentifiers() {
    assertThat(VectorScenario.values()).hasSize(7);
    for (String removed : java.util.List.of("hnsw-hamming", "hnsw-jaccard", "hybrid")) {
      assertThatThrownBy(() -> VectorScenario.fromId(removed)).isInstanceOf(IllegalArgumentException.class);
    }
    assertThat(VectorScenario.fromId("HNSW-COSINE")).isEqualTo(VectorScenario.HNSW_COSINE);
    assertThatThrownBy(() -> VectorScenario.fromId("hnsw-cosine; drop table users"))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
