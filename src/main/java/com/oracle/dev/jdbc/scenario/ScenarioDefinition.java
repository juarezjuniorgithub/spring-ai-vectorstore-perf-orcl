package com.oracle.dev.jdbc.scenario;

import org.springframework.ai.vectorstore.oracle.OracleVectorStore.OracleVectorStoreDistanceType;
import org.springframework.ai.vectorstore.oracle.OracleVectorStore.OracleVectorStoreIndexType;

public record ScenarioDefinition(String id, String tableName, OracleVectorStoreDistanceType metric,
    OracleVectorStoreIndexType indexStrategy, String metricGuidance, String indexGuidance) {

}
