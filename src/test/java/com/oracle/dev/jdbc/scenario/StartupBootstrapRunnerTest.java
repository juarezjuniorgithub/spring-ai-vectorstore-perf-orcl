package com.oracle.dev.jdbc.scenario;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;

class StartupBootstrapRunnerTest {

  private final ScenarioBootstrapService bootstrap = mock(ScenarioBootstrapService.class);
  private final StartupBootstrapRunner runner = new StartupBootstrapRunner(bootstrap);

  @Test
  void recreatesScenarioDataOnEveryStartup() {
    when(bootstrap.bootstrap(true)).thenReturn(List.of());

    runner.run(new DefaultApplicationArguments(new String[0]));

    verify(bootstrap).bootstrap(true);
  }

  @Test
  void failsStartupWhenRequiredBootstrapWorkFails() {
    when(bootstrap.bootstrap(true)).thenThrow(new IllegalStateException("Database unavailable"));

    assertThatThrownBy(() -> runner.run(new DefaultApplicationArguments(new String[0])))
        .isInstanceOf(IllegalStateException.class).hasMessage("Database unavailable");
  }
}
