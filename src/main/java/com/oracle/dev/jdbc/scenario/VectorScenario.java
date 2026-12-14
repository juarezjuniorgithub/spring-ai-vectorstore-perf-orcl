package com.oracle.dev.jdbc.scenario;

import java.util.Arrays;

import org.springframework.ai.vectorstore.oracle.OracleVectorStore.OracleVectorStoreDistanceType;
import org.springframework.ai.vectorstore.oracle.OracleVectorStore.OracleVectorStoreIndexType;

public enum VectorScenario {
  EXACT_COSINE("exact-cosine", "OVS_EXACT_COSINE", OracleVectorStoreDistanceType.COSINE,
      OracleVectorStoreIndexType.NONE),
  HNSW_COSINE("hnsw-cosine", "OVS_HNSW_COSINE", OracleVectorStoreDistanceType.COSINE, OracleVectorStoreIndexType.HNSW),
  IVF_COSINE("ivf-cosine", "OVS_IVF_COSINE", OracleVectorStoreDistanceType.COSINE, OracleVectorStoreIndexType.IVF),
  HNSW_DOT("hnsw-dot", "OVS_HNSW_DOT", OracleVectorStoreDistanceType.DOT, OracleVectorStoreIndexType.HNSW),
  HNSW_EUCLIDEAN("hnsw-euclidean", "OVS_HNSW_EUCLIDEAN", OracleVectorStoreDistanceType.EUCLIDEAN,
      OracleVectorStoreIndexType.HNSW),
  IVF_EUCLIDEAN_SQUARED("ivf-euclidean-squared", "OVS_IVF_EUCLIDEAN_SQ",
      OracleVectorStoreDistanceType.EUCLIDEAN_SQUARED, OracleVectorStoreIndexType.IVF),
  EXACT_MANHATTAN("exact-manhattan", "OVS_EXACT_MANHATTAN", OracleVectorStoreDistanceType.MANHATTAN,
      OracleVectorStoreIndexType.NONE);

  private final String id;
  private final String tableName;
  private final OracleVectorStoreDistanceType metric;
  private final OracleVectorStoreIndexType indexStrategy;

  VectorScenario(String id, String tableName, OracleVectorStoreDistanceType metric,
      OracleVectorStoreIndexType indexStrategy) {
    this.id = id;
    this.tableName = tableName;
    this.metric = metric;
    this.indexStrategy = indexStrategy;
  }

  public String id() {
    return id;
  }

  public String tableName() {
    return tableName;
  }

  public OracleVectorStoreDistanceType metric() {
    return metric;
  }

  public OracleVectorStoreIndexType indexStrategy() {
    return indexStrategy;
  }

  public String indexName() {
    return "VECTOR_INDEX_" + tableName;
  }

  public static VectorScenario fromId(String id) {
    return Arrays.stream(values()).filter(scenario -> scenario.id.equalsIgnoreCase(id)).findFirst()
        .orElseThrow(() -> new IllegalArgumentException("Unknown scenario: " + id));
  }
}
