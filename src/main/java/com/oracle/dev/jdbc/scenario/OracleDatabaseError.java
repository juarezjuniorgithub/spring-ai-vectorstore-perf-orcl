package com.oracle.dev.jdbc.scenario;

import java.sql.SQLException;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

public final class OracleDatabaseError {

  public static final int VECTOR_MEMORY_EXHAUSTED_CODE = 51962;
  public static final String VECTOR_MEMORY_GUIDANCE = "HNSW physical indexes were not created because Oracle "
      + "Vector Pool memory is unavailable (ORA-51962). Searches still work without a physical HNSW index. "
      + "Ask the database administrator to set vector_memory_size to a positive value, then rerun bootstrap.";

  private OracleDatabaseError() {
  }

  public static boolean isVectorMemoryExhausted(Throwable failure) {
    Set<Throwable> inspected = Collections.newSetFromMap(new IdentityHashMap<>());
    Throwable current = failure;
    while (current != null && inspected.add(current)) {
      if (current instanceof SQLException sqlException && sqlException.getErrorCode() == VECTOR_MEMORY_EXHAUSTED_CODE) {
        return true;
      }
      String message = current.getMessage();
      if (message != null && message.contains("ORA-" + VECTOR_MEMORY_EXHAUSTED_CODE)) {
        return true;
      }
      current = current.getCause();
    }
    return false;
  }
}
