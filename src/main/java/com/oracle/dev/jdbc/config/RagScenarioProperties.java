package com.oracle.dev.jdbc.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "rag.scenarios")
public class RagScenarioProperties {

  private int hnswTargetAccuracy = 95;
  private int ivfTargetAccuracy = 90;
  private int pdfMaxChunks = 80;

  public int getHnswTargetAccuracy() {
    return hnswTargetAccuracy;
  }

  public void setHnswTargetAccuracy(int hnswTargetAccuracy) {
    this.hnswTargetAccuracy = hnswTargetAccuracy;
  }

  public int getIvfTargetAccuracy() {
    return ivfTargetAccuracy;
  }

  public void setIvfTargetAccuracy(int ivfTargetAccuracy) {
    this.ivfTargetAccuracy = ivfTargetAccuracy;
  }

  public int getPdfMaxChunks() {
    return pdfMaxChunks;
  }

  public void setPdfMaxChunks(int pdfMaxChunks) {
    this.pdfMaxChunks = pdfMaxChunks;
  }

}
