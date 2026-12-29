package ro.mpp.exam;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Properties;
import java.util.logging.Logger;

public record ClientConfig(String tcpHost, int tcpPort, String apiBaseUrl) {

    private static final Logger LOGGER = Logger.getLogger(ClientConfig.class.getName());

    public static final String DEFAULT_TCP_HOST = "localhost";
    public static final int DEFAULT_TCP_PORT = 5000;
    public static final String DEFAULT_API_BASE_URL = "http://localhost:5294/api";

    public static final String PROP_TCP_HOST = "tcp.host";
    public static final String PROP_TCP_PORT = "tcp.port";
    public static final String PROP_API_BASE_URL = "api.baseUrl";

    public static final String SYS_TCP_HOST = "rps.tcp.host";
    public static final String SYS_TCP_PORT = "rps.tcp.port";
    public static final String SYS_API_BASE_URL = "rps.api.baseUrl";

    public ClientConfig {
        tcpHost = (tcpHost == null || tcpHost.isBlank()) ? DEFAULT_TCP_HOST : tcpHost.trim();
        tcpPort = isValidPort(tcpPort) ? tcpPort : DEFAULT_TCP_PORT;
        apiBaseUrl = normalizeApiBaseUrl(apiBaseUrl);
    }

    public static ClientConfig load(List<String> rawArgs) {
        Properties fileProps = new Properties();
        try (InputStream in = ClientConfig.class.getResourceAsStream("client.properties")) {
            if (in != null) {
                fileProps.load(in);
            }
        } catch (IOException ex) {
            LOGGER.warning("Could not read client.properties, using defaults: " + ex.getMessage());
        }
        return load(fileProps, rawArgs, System.getProperties());
    }

    public static ClientConfig load(
            Properties fileProperties,
            List<String> rawArgs,
            Properties systemProperties) {

        String host = DEFAULT_TCP_HOST;
        int port = DEFAULT_TCP_PORT;
        String apiBaseUrl = DEFAULT_API_BASE_URL;

        // 1. client.properties overrides defaults
        if (fileProperties != null) {
            host = overrideNonBlank(host, fileProperties.getProperty(PROP_TCP_HOST));
            port = parsePortOrFallback(fileProperties.getProperty(PROP_TCP_PORT), port);
            apiBaseUrl = overrideNonBlank(apiBaseUrl, fileProperties.getProperty(PROP_API_BASE_URL));
        }

        // 2. CLI arguments (--host=..., --port=..., --api=...) override client.properties
        if (rawArgs != null) {
            for (int i = 0; i < rawArgs.size(); i++) {
                String arg = rawArgs.get(i);
                if (arg == null) {
                    continue;
                }
                if (arg.startsWith("--host=")) {
                    host = overrideNonBlank(host, arg.substring("--host=".length()));
                } else if (arg.equals("--host") && i + 1 < rawArgs.size()) {
                    host = overrideNonBlank(host, rawArgs.get(++i));
                } else if (arg.startsWith("--port=")) {
                    port = parsePortOrFallback(arg.substring("--port=".length()), port);
                } else if (arg.equals("--port") && i + 1 < rawArgs.size()) {
                    port = parsePortOrFallback(rawArgs.get(++i), port);
                } else if (arg.startsWith("--api=")) {
                    apiBaseUrl = overrideNonBlank(apiBaseUrl, arg.substring("--api=".length()));
                } else if (arg.equals("--api") && i + 1 < rawArgs.size()) {
                    apiBaseUrl = overrideNonBlank(apiBaseUrl, rawArgs.get(++i));
                }
            }
        }

        // 3. Java system properties (rps.tcp.host, rps.tcp.port, rps.api.baseUrl) have highest precedence
        if (systemProperties != null) {
            host = overrideNonBlank(host, systemProperties.getProperty(SYS_TCP_HOST));
            port = parsePortOrFallback(systemProperties.getProperty(SYS_TCP_PORT), port);
            apiBaseUrl = overrideNonBlank(apiBaseUrl, systemProperties.getProperty(SYS_API_BASE_URL));
        }

        return new ClientConfig(host, port, apiBaseUrl);
    }

    public static boolean isValidPort(int port) {
        return port >= 1 && port <= 65535;
    }

    public static int parsePortOrFallback(String value, int fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            int parsed = Integer.parseInt(value.trim());
            return isValidPort(parsed) ? parsed : fallback;
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    private static String overrideNonBlank(String current, String candidate) {
        return (candidate == null || candidate.isBlank()) ? current : candidate.trim();
    }

    private static String normalizeApiBaseUrl(String url) {
        if (url == null || url.isBlank()) {
            return DEFAULT_API_BASE_URL;
        }
        String trimmed = url.trim();
        while (trimmed.endsWith("/") && trimmed.length() > 1) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed;
    }
}
