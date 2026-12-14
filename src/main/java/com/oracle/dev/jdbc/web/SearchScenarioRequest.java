package com.oracle.dev.jdbc.web;

public record SearchScenarioRequest(String query, Integer topK, String category, Double similarityThreshold,
    String filterExpression, Boolean exact) {
}
