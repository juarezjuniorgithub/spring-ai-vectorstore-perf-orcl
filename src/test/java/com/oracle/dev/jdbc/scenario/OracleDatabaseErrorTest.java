package com.oracle.dev.jdbc.scenario;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;
import org.junit.jupiter.api.Test;

class OracleDatabaseErrorTest {

  @Test
  void recognizesVectorMemoryErrorByOracleErrorCode() {
    SQLException error = new SQLException("vector memory unavailable", "99999",
        OracleDatabaseError.VECTOR_MEMORY_EXHAUSTED_CODE);

    assertThat(OracleDatabaseError.isVectorMemoryExhausted(error)).isTrue();
  }

  @Test
  void recognizesWrappedVectorMemoryErrorByOracleMessage() {
    RuntimeException error = new RuntimeException("index creation failed",
        new SQLException("ORA-51962: The vector memory area is out of space for the current container."));

    assertThat(OracleDatabaseError.isVectorMemoryExhausted(error)).isTrue();
  }

  @Test
  void doesNotClassifyUnrelatedDatabaseErrorsAsVectorMemoryExhaustion() {
    SQLException error = new SQLException("ORA-00942: table or view does not exist", "42000", 942);

    assertThat(OracleDatabaseError.isVectorMemoryExhausted(error)).isFalse();
  }
}
