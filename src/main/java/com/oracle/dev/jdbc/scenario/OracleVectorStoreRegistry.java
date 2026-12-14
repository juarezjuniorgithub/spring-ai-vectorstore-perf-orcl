package com.oracle.dev.jdbc.scenario;

import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.oracle.OracleVectorStore;
import org.springframework.ai.vectorstore.oracle.OracleVectorStore.OracleVectorStoreIndexType;
import org.springframework.ai.vectorstore.oracle.autoconfigure.OracleVectorStoreProperties;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.oracle.dev.jdbc.config.RagScenarioProperties;

@Component
public class OracleVectorStoreRegistry {

  private final JdbcTemplate jdbc;
  private final EmbeddingModel embeddings;
  private final OracleVectorStoreProperties properties;
  private final RagScenarioProperties tuning;
  private final Map<VectorScenario, OracleVectorStore> stores = new EnumMap<>(VectorScenario.class);
  private final Map<VectorScenario, OracleVectorStore> exactStores = new EnumMap<>(VectorScenario.class);

  public OracleVectorStoreRegistry(JdbcTemplate jdbc, EmbeddingModel embeddings, OracleVectorStoreProperties properties,
      RagScenarioProperties tuning, OracleVectorStore oracleVectorStore) {
    this.jdbc = jdbc;
    this.embeddings = embeddings;
    this.properties = properties;
    this.tuning = tuning;
    if (!properties.getTableName().matches("[A-Za-z][A-Za-z0-9_]{0,80}")) {
      throw new IllegalStateException("OracleVectorStore table-name must be a simple Oracle identifier");
    }
    if (properties.isRemoveExistingVectorStoreTable()) {
      throw new IllegalStateException("Use explicit bootstrap reset; remove-existing-vector-store-table must be false");
    }
    for (VectorScenario scenario : VectorScenario.values()) {
      stores.put(scenario, scenario == VectorScenario.IVF_COSINE ? oracleVectorStore
          : builder(scenario, false).initializeSchema(false).build());
      exactStores.put(scenario, builder(scenario, true).initializeSchema(false).build());
    }
  }

  public OracleVectorStore store(VectorScenario scenario, boolean exact) {
    return (exact ? exactStores : stores).get(scenario);
  }

  public String tableName(VectorScenario scenario) {
    return scenario == VectorScenario.IVF_COSINE ? properties.getTableName().toUpperCase() : scenario.tableName();
  }

  private OracleVectorStore.Builder builder(VectorScenario scenario, boolean exact) {
    return OracleVectorStore.builder(jdbc, embeddings).tableName(tableName(scenario))
        .dimensions(properties.getDimensions()).distanceType(scenario.metric()).indexType(scenario.indexStrategy())
        .forcedNormalization(properties.isForcedNormalization())
        .searchAccuracy(exact || scenario.indexStrategy() == OracleVectorStoreIndexType.NONE
            ? OracleVectorStore.DEFAULT_SEARCH_ACCURACY
            : accuracy(scenario));
  }

  public int accuracy(VectorScenario scenario) {
    if (scenario == VectorScenario.IVF_COSINE) {
      return properties.getSearchAccuracy();
    }
    return scenario.indexStrategy() == OracleVectorStoreIndexType.IVF ? tuning.getIvfTargetAccuracy()
        : tuning.getHnswTargetAccuracy();
  }

  public boolean normalized() {
    return properties.isForcedNormalization();
  }

  public int dropScenarioTables() {
    if (!properties.isInitializeSchema()) {
      throw new IllegalStateException(
          "Recreating scenario tables requires spring.ai.vectorstore.oracle.initialize-schema=true");
    }
    int dropped = 0;
    for (VectorScenario scenario : VectorScenario.values()) {
      if (tableExists(scenario)) {
        jdbc.execute("DROP TABLE " + tableName(scenario) + " PURGE");
        dropped++;
      }
    }
    return dropped;
  }

  public void initializeTable(VectorScenario scenario) {
    if (!properties.isInitializeSchema()) {
      if (!tableExists(scenario)) {
        throw new IllegalStateException("Initialize the OracleVectorStore schema or enable initialize-schema");
      }
      return;
    }
    // Defer index creation until after ingestion; let OracleVectorStore own its
    // schema.
    initialize(builder(scenario, true).indexType(OracleVectorStoreIndexType.NONE).initializeSchema(true).build());
  }

  public void initializeIndex(VectorScenario scenario) {
    if (scenario.indexStrategy() == OracleVectorStoreIndexType.NONE || indexExists(scenario)
        || !properties.isInitializeSchema()) {
      return;
    }
    if (scenario.indexStrategy() == OracleVectorStoreIndexType.IVF) {
      initialize(builder(scenario, false).initializeSchema(true).build());
    } else {
      // Spring AI 2.1.0 declares HNSW but its HNSW creation branch is disabled.
      jdbc.execute("CREATE VECTOR INDEX VECTOR_INDEX_" + tableName(scenario) + " ON " + tableName(scenario)
          + " (embedding) ORGANIZATION INMEMORY NEIGHBOR GRAPH DISTANCE " + scenario.metric().name()
          + " WITH TARGET ACCURACY " + accuracy(scenario));
    }
  }

  private void initialize(OracleVectorStore store) {
    try {
      store.afterPropertiesSet();
    } catch (RuntimeException exception) {
      throw exception;
    } catch (Exception exception) {
      throw new IllegalStateException("OracleVectorStore schema initialization failed", exception);
    }
  }

  public boolean tableExists(VectorScenario scenario) {
    return jdbc.queryForObject("SELECT COUNT(*) FROM USER_TABLES WHERE TABLE_NAME = ?", Integer.class,
        tableName(scenario)) > 0;
  }

  public boolean indexExists(VectorScenario scenario) {
    if (scenario.indexStrategy() == OracleVectorStoreIndexType.NONE) {
      return false;
    }
    return jdbc.queryForObject("SELECT COUNT(*) FROM USER_INDEXES WHERE TABLE_NAME = ? AND INDEX_TYPE = 'VECTOR'",
        Integer.class, tableName(scenario)) > 0;
  }

  public Set<String> documentIds(VectorScenario scenario) {
    return new HashSet<>(jdbc.queryForList("SELECT id FROM " + tableName(scenario), String.class));
  }

  public ScenarioStatus status(VectorScenario scenario) {
    boolean exists = tableExists(scenario);
    long count = exists ? jdbc.queryForObject("SELECT COUNT(*) FROM " + tableName(scenario), Long.class) : 0;
    return new ScenarioStatus(scenario.id(), tableName(scenario), scenario.metric(), scenario.indexStrategy(), exists,
        indexExists(scenario), count);
  }

  public Map<String, Object> details(VectorScenario scenario) {
    OracleVectorStore store = store(scenario, false);
    Object client = store.getNativeClient().orElseThrow();
    return Map.of("implementation", store.getClass().getName(), "nativeClient", client.getClass().getName(), "table",
        store.getTableName(), "metric", scenario.metric(), "indexStrategy", scenario.indexStrategy(), "dimensions",
        properties.getDimensions(), "forcedNormalization", normalized(), "searchAccuracy",
        scenario.indexStrategy() != OracleVectorStoreIndexType.NONE ? accuracy(scenario)
            : OracleVectorStore.DEFAULT_SEARCH_ACCURACY,
        "physicalIndexExists", indexExists(scenario));
  }
}
