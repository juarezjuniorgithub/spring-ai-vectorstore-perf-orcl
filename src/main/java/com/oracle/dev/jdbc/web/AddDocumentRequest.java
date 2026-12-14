package com.oracle.dev.jdbc.web;

import java.util.Map;

public record AddDocumentRequest(String content, String category, String id, Map<String, Object> metadata) {
}
