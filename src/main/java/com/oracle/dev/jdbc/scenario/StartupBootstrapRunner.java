package com.oracle.dev.jdbc.scenario;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
public class StartupBootstrapRunner implements ApplicationRunner {

  private static final Logger LOGGER = LoggerFactory.getLogger(StartupBootstrapRunner.class);

  private final ScenarioBootstrapService bootstrap;

  public StartupBootstrapRunner(ScenarioBootstrapService bootstrap) {
    this.bootstrap = bootstrap;
  }

  @Override
  public void run(ApplicationArguments arguments) {
    LOGGER.info("Startup RAG bootstrap beginning mode=recreate-all-scenarios");
    List<ScenarioStatus> statuses = bootstrap.bootstrap(true);
    for (ScenarioStatus status : statuses) {
      LOGGER.info("Startup scenario ready scenario={} table={} rows={} physicalIndex={}", status.id(),
          status.tableName(), status.documentCount(), status.indexExists());
    }
    LOGGER.info("Startup RAG bootstrap completed scenarioCount={} warnings={}", statuses.size(),
        bootstrap.warnings().size());
  }
}
