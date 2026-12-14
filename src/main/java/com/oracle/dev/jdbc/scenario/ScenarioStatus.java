package com.oracle.dev.jdbc.scenario;

import org.springframework.ai.vectorstore.oracle.OracleVectorStore.OracleVectorStoreDistanceType;
import org.springframework.ai.vectorstore.oracle.OracleVectorStore.OracleVectorStoreIndexType;

public record ScenarioStatus(String id, String tableName, OracleVectorStoreDistanceType metric,
    OracleVectorStoreIndexType indexStrategy, boolean tableExists, boolean indexExists, long documentCount) {
}
