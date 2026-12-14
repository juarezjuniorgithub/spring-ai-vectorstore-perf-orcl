package com.oracle.dev.jdbc.scenario;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.springframework.ai.vectorstore.oracle.OracleVectorStore.OracleVectorStoreDistanceType;
import org.springframework.ai.vectorstore.oracle.OracleVectorStore.OracleVectorStoreIndexType;
import org.springframework.stereotype.Component;

@Component
public class ScenarioCatalog {

  private static final Map<OracleVectorStoreDistanceType, String> METRIC_GUIDANCE = Map.of(
      OracleVectorStoreDistanceType.COSINE, "Semantic text retrieval; the usual default for text embeddings.",
      OracleVectorStoreDistanceType.DOT, "Use with vectors whose model training and normalization support dot product.",
      OracleVectorStoreDistanceType.EUCLIDEAN, "Straight-line distance for geometric or image-like embeddings.",
      OracleVectorStoreDistanceType.EUCLIDEAN_SQUARED, "Euclidean ranking without the square-root calculation.",
      OracleVectorStoreDistanceType.MANHATTAN,
      "Sum of coordinate differences; useful for selected high-dimensional spaces.");

  private static final Map<OracleVectorStoreIndexType, String> INDEX_GUIDANCE = Map.of(OracleVectorStoreIndexType.NONE,
      "Exact exhaustive search; deterministic recall baseline.", OracleVectorStoreIndexType.HNSW,
      "In-memory neighbor graph ANN search; optimize latency and recall.", OracleVectorStoreIndexType.IVF,
      "Neighbor partitions ANN search; suited to transactional or scale-out workloads.");

  public List<ScenarioDefinition> list() {
    return Arrays.stream(VectorScenario.values())
        .map(scenario -> new ScenarioDefinition(scenario.id(), scenario.tableName(), scenario.metric(),
            scenario.indexStrategy(), METRIC_GUIDANCE.get(scenario.metric()),
            INDEX_GUIDANCE.get(scenario.indexStrategy())))
        .toList();
  }

  public VectorScenario find(String scenarioId) {
    return VectorScenario.fromId(scenarioId);
  }

}
