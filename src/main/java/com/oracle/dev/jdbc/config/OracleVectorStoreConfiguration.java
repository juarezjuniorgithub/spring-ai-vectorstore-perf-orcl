package com.oracle.dev.jdbc.config;

import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.oracle.OracleVectorStore;
import org.springframework.ai.vectorstore.oracle.autoconfigure.OracleVectorStoreProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

@Configuration
@EnableConfigurationProperties(OracleVectorStoreProperties.class)
public class OracleVectorStoreConfiguration {

  @Bean
  OracleVectorStore oracleVectorStore(JdbcTemplate jdbc, EmbeddingModel embeddings,
      OracleVectorStoreProperties properties) {
    if (properties.getDistanceType() != OracleVectorStore.DEFAULT_DISTANCE_TYPE
        || properties.getIndexType() != OracleVectorStore.DEFAULT_INDEX_TYPE) {
      throw new IllegalStateException("The ivf-cosine baseline requires distance-type=COSINE and index-type=IVF; "
          + "use the scenario selector to compare other metrics and indexes.");
    }
    return OracleVectorStore.builder(jdbc, embeddings).tableName(properties.getTableName())
        .dimensions(properties.getDimensions()).distanceType(properties.getDistanceType())
        .indexType(properties.getIndexType()).forcedNormalization(properties.isForcedNormalization())
        .searchAccuracy(properties.getSearchAccuracy()).initializeSchema(false).build();
  }
}
