package com.oracle.dev.jdbc.rag;

import java.util.List;

import com.oracle.dev.jdbc.scenario.ScenarioDocument;

public record RagAnswer(String question, String answer, List<ScenarioDocument> sources) {

}
