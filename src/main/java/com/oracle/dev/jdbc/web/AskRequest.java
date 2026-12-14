package com.oracle.dev.jdbc.web;

public record AskRequest(String question, Integer topK, String scenarioId, String category, Double similarityThreshold,
    String filterExpression, Boolean exact) {
}
