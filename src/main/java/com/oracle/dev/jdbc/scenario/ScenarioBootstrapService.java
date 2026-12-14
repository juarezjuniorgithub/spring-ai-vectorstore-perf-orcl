package com.oracle.dev.jdbc.scenario;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.pdf.PagePdfDocumentReader;
import org.springframework.ai.reader.pdf.config.PdfDocumentReaderConfig;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

import com.oracle.dev.jdbc.config.RagScenarioProperties;

@Service
public class ScenarioBootstrapService {

  private static final Logger LOGGER = LoggerFactory.getLogger(ScenarioBootstrapService.class);
  private final OracleVectorStoreRegistry registry;
  private final OracleVectorStoreService stores;
  private final RagScenarioProperties properties;
  private final Resource pdf;
  private volatile List<String> latestWarnings = List.of();

  public ScenarioBootstrapService(OracleVectorStoreRegistry registry, OracleVectorStoreService stores,
      RagScenarioProperties properties,
      @Value("classpath:/pdf/Whats-in-OracleDB23ai-for-Java-Developers.pdf") Resource pdf) {
    this.registry = registry;
    this.stores = stores;
    this.properties = properties;
    this.pdf = pdf;
  }

  public synchronized List<ScenarioStatus> bootstrap(boolean recreate) {
    long start = System.nanoTime();
    List<String> warnings = new ArrayList<>();
    List<Document> documents = loadPdfDocuments();
    LOGGER.info("OracleVectorStore bootstrap started reset={} chunks={}", recreate, documents.size());
    if (recreate) {
      int dropped = registry.dropScenarioTables();
      LOGGER.info("Scenario tables cleared before ingestion dropped={} scenarioCount={}", dropped,
          VectorScenario.values().length);
    }
    for (VectorScenario scenario : VectorScenario.values()) {
      registry.initializeTable(scenario);
      Set<String> existing = registry.documentIds(scenario);
      List<Document> missing = documents.stream().filter(document -> !existing.contains(document.getId())).toList();
      stores.addDocuments(scenario, missing);
      try {
        registry.initializeIndex(scenario);
      } catch (RuntimeException exception) {
        String message = OracleDatabaseError.isVectorMemoryExhausted(exception)
            ? OracleDatabaseError.VECTOR_MEMORY_GUIDANCE
            : "Index creation failed for " + scenario.id() + "; check database privileges and index prerequisites.";
        if (!warnings.contains(message)) {
          warnings.add(message);
        }
        LOGGER.warn("Optional index unavailable scenario={} guidance={}", scenario.id(), message);
      }
    }
    latestWarnings = List.copyOf(warnings);
    LOGGER.info("OracleVectorStore bootstrap completed scenarioCount={} warnings={} durationMs={}",
        VectorScenario.values().length, warnings.size(), (System.nanoTime() - start) / 1_000_000);
    return statuses();
  }

  public List<ScenarioStatus> statuses() {
    return Arrays.stream(VectorScenario.values()).map(registry::status).toList();
  }

  public List<String> warnings() {
    return latestWarnings;
  }

  private List<Document> loadPdfDocuments() {
    int limit = properties.getPdfMaxChunks();
    if (limit < 1 || limit > 2000) {
      throw new IllegalStateException("rag.scenarios.pdf-max-chunks must be between 1 and 2000");
    }
    PagePdfDocumentReader reader = new PagePdfDocumentReader(pdf,
        PdfDocumentReaderConfig.builder().withPagesPerDocument(1).withPageTopMargin(0).withPageBottomMargin(0).build());
    TokenTextSplitter splitter = TokenTextSplitter.builder().withChunkSize(700).withMinChunkSizeChars(250)
        .withMinChunkLengthToEmbed(50).withMaxNumChunks(2000).withKeepSeparator(true).build();
    List<Document> chunks = splitter.apply(reader.read());
    List<Document> documents = new ArrayList<>();
    for (Document chunk : chunks) {
      String text = chunk.getText();
      if (text == null || text.isBlank()) {
        continue;
      }
      text = text.replace('\u0000', ' ').trim();
      if (text.length() < 50) {
        continue;
      }
      int ordinal = documents.size();
      Map<String, Object> metadata = new HashMap<>();
      chunk.getMetadata().forEach((key, value) -> {
        if (value instanceof String || value instanceof Integer || value instanceof Boolean || value instanceof Double
            || value instanceof Float) {
          metadata.put(key, value);
        }
      });
      metadata.put("source", pdf.getFilename());
      metadata.put("chunk", ordinal);
      metadata.put("category", "oracle-db-26ai-java");
      metadata.put("collection", OracleVectorStoreService.COLLECTION);
      String id = UUID
          .nameUUIDFromBytes((pdf.getFilename() + ":" + ordinal + ":" + text).getBytes(StandardCharsets.UTF_8))
          .toString();
      documents.add(Document.builder().id(id).text(text).metadata(metadata).build());
      if (documents.size() == limit) {
        break;
      }
    }
    if (documents.isEmpty()) {
      throw new IllegalStateException("No usable text was extracted from the PDF");
    }
    LOGGER.info("PDF prepared source={} chunkCount={} metadataPreserved=true", pdf.getFilename(), documents.size());
    return documents;
  }
}
