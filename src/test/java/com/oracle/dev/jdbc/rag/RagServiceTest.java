package com.oracle.dev.jdbc.rag;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.oracle.dev.jdbc.scenario.OracleVectorStoreService;
import com.oracle.dev.jdbc.scenario.VectorScenario;
import com.oracle.dev.jdbc.web.AskRequest;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;

class RagServiceTest {
  @Test
  void selectedScenarioUsesOracleVectorStoreAndEmptyRetrievalSkipsChat() {
    OracleVectorStoreService stores = mock(OracleVectorStoreService.class);
    ChatModel chat = mock(ChatModel.class);
    when(stores.search(any(), any())).thenReturn(List.of());
    RagAnswer result = new RagService(chat, stores)
        .answer(new AskRequest("JDBC?", 3, "exact-manhattan", null, null, null, true));
    verify(stores).search(eq(VectorScenario.EXACT_MANHATTAN), any());
    verifyNoInteractions(chat);
    assertThat(result.sources()).isEmpty();
    assertThat(result.answer()).contains("No matching documents");
  }
}
