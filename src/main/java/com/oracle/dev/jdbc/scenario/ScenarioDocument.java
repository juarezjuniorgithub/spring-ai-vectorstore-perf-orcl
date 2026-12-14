package com.oracle.dev.jdbc.scenario;

import java.util.Map;

public record ScenarioDocument(String id, String content, String category, double distance, Double score,
    Map<String, Object> metadata) {

}
