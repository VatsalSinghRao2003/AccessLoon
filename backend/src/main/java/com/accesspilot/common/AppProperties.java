package com.accesspilot.common;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "accesspilot")
public class AppProperties {

    private Security security = new Security();
    private Ai ai = new Ai();

    public Security getSecurity() { return security; }
    public void setSecurity(Security security) { this.security = security; }
    public Ai getAi() { return ai; }
    public void setAi(Ai ai) { this.ai = ai; }

    public static class Security {
        private String jwtSecret;
        private long jwtExpirationMinutes = 480;
        private String corsAllowedOrigins = "http://localhost:5173";

        public String getJwtSecret() { return jwtSecret; }
        public void setJwtSecret(String jwtSecret) { this.jwtSecret = jwtSecret; }
        public long getJwtExpirationMinutes() { return jwtExpirationMinutes; }
        public void setJwtExpirationMinutes(long jwtExpirationMinutes) { this.jwtExpirationMinutes = jwtExpirationMinutes; }
        public String getCorsAllowedOrigins() { return corsAllowedOrigins; }
        public void setCorsAllowedOrigins(String corsAllowedOrigins) { this.corsAllowedOrigins = corsAllowedOrigins; }
    }

    public static class Ai {
        private String mode = "local-agent";
        private String ollamaBaseUrl = "http://localhost:11434";
        private String ollamaModel = "llama3.2";
        private String openaiApiKey = "";
        private String openaiModel = "gpt-4o-mini";
        private int maxRetrievalChunks = 6;
        private int chunkSizeChars = 900;
        private int chunkOverlapChars = 140;

        public String getMode() { return mode; }
        public void setMode(String mode) { this.mode = mode; }
        public String getOllamaBaseUrl() { return ollamaBaseUrl; }
        public void setOllamaBaseUrl(String ollamaBaseUrl) { this.ollamaBaseUrl = ollamaBaseUrl; }
        public String getOllamaModel() { return ollamaModel; }
        public void setOllamaModel(String ollamaModel) { this.ollamaModel = ollamaModel; }
        public String getOpenaiApiKey() { return openaiApiKey; }
        public void setOpenaiApiKey(String openaiApiKey) { this.openaiApiKey = openaiApiKey; }
        public String getOpenaiModel() { return openaiModel; }
        public void setOpenaiModel(String openaiModel) { this.openaiModel = openaiModel; }
        public int getMaxRetrievalChunks() { return maxRetrievalChunks; }
        public void setMaxRetrievalChunks(int maxRetrievalChunks) { this.maxRetrievalChunks = maxRetrievalChunks; }
        public int getChunkSizeChars() { return chunkSizeChars; }
        public void setChunkSizeChars(int chunkSizeChars) { this.chunkSizeChars = chunkSizeChars; }
        public int getChunkOverlapChars() { return chunkOverlapChars; }
        public void setChunkOverlapChars(int chunkOverlapChars) { this.chunkOverlapChars = chunkOverlapChars; }
    }
}
