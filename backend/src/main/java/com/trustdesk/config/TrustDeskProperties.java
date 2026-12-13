package com.trustdesk.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

/** Typed view of the "trustdesk.*" settings in application.yml (overridable via environment variables). */
@ConfigurationProperties(prefix = "trustdesk")
public class TrustDeskProperties {

    private String dataDir = "";
    private boolean seedOnStartup = true;
    private Auth auth = new Auth();
    private Ai ai = new Ai();
    private Retrieval retrieval = new Retrieval();
    private Eval eval = new Eval();

    public String getDataDir() { return dataDir; }
    public void setDataDir(String dataDir) { this.dataDir = dataDir; }
    public boolean isSeedOnStartup() { return seedOnStartup; }
    public void setSeedOnStartup(boolean seedOnStartup) { this.seedOnStartup = seedOnStartup; }
    public Auth getAuth() { return auth; }
    public void setAuth(Auth auth) { this.auth = auth; }
    public Ai getAi() { return ai; }
    public void setAi(Ai ai) { this.ai = ai; }
    public Retrieval getRetrieval() { return retrieval; }
    public void setRetrieval(Retrieval retrieval) { this.retrieval = retrieval; }
    public Eval getEval() { return eval; }
    public void setEval(Eval eval) { this.eval = eval; }

    public static class Auth {
        private String tokenSecret = "change-me";
        private long tokenTtlMinutes = 720;
        private List<User> users = new ArrayList<>();

        public String getTokenSecret() { return tokenSecret; }
        public void setTokenSecret(String tokenSecret) { this.tokenSecret = tokenSecret; }
        public long getTokenTtlMinutes() { return tokenTtlMinutes; }
        public void setTokenTtlMinutes(long tokenTtlMinutes) { this.tokenTtlMinutes = tokenTtlMinutes; }
        public List<User> getUsers() { return users; }
        public void setUsers(List<User> users) { this.users = users; }
    }

    public static class User {
        private String username;
        private String password;
        private String role;

        public String getUsername() { return username; }
        public void setUsername(String username) { this.username = username; }
        public String getPassword() { return password; }
        public void setPassword(String password) { this.password = password; }
        public String getRole() { return role; }
        public void setRole(String role) { this.role = role; }
    }

    public static class Ai {
        private String provider = "deterministic";
        private OpenAi openai = new OpenAi();

        public String getProvider() { return provider; }
        public void setProvider(String provider) { this.provider = provider; }
        public OpenAi getOpenai() { return openai; }
        public void setOpenai(OpenAi openai) { this.openai = openai; }
    }

    public static class OpenAi {
        private String baseUrl = "https://api.openai.com/v1";
        private String apiKey = "";
        private String model = "gpt-4o-mini";
        private int timeoutSeconds = 20;

        public String getBaseUrl() { return baseUrl; }
        public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }
        public String getApiKey() { return apiKey; }
        public void setApiKey(String apiKey) { this.apiKey = apiKey; }
        public String getModel() { return model; }
        public void setModel(String model) { this.model = model; }
        public int getTimeoutSeconds() { return timeoutSeconds; }
        public void setTimeoutSeconds(int timeoutSeconds) { this.timeoutSeconds = timeoutSeconds; }
    }

    public static class Retrieval {
        private int topK = 4;

        public int getTopK() { return topK; }
        public void setTopK(int topK) { this.topK = topK; }
    }

    public static class Eval {
        private boolean runAndExit = false;
        private String reportDir = "reports";

        public boolean isRunAndExit() { return runAndExit; }
        public void setRunAndExit(boolean runAndExit) { this.runAndExit = runAndExit; }
        public String getReportDir() { return reportDir; }
        public void setReportDir(String reportDir) { this.reportDir = reportDir; }
    }
}
