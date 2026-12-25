package dev.lupa.spring;

import java.io.File;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Brings the Lupa agent into this JVM, if it is not here yet, and connects it to a Lupa server.
 * Uses nothing but the JDK, so it can be tried without Spring.
 *
 * <p>Two ways in. If the application was started with {@code -javaagent:lupa-agent.jar}, the agent
 * is already here and only needs the server address. Otherwise the agent is loaded into the running
 * JVM, from the path given or else from the Lupa server, which carries the one agent; that
 * needs a full JDK, not a JRE.
 */
public final class LupaBootstrap {

    private LupaBootstrap() {
    }

    /** Answers one sentence for the log. Never throws: the application must not suffer from this. Warnings go to standard error. */
    public static String start(String server, String app, String key, String agentJar, List<String> mask, int port) {
        return start(server, app, key, agentJar, mask, port, warning -> System.err.println("Lupa warning: " + warning));
    }

    /** As above; a warning, such as fetching the agent over plain http, is handed to {@code warn} instead. */
    public static String start(String server, String app, String key, String agentJar, List<String> mask, int port, Consumer<String> warn) {
        try {
            if (server == null || server.isBlank()) {
                return System.getProperty("lupa.agent") != null
                        ? "Lupa: the agent was started with -javaagent and keeps the settings given there; lupa.server is not set"
                        : "Lupa is off: lupa.server is not set";
            }
            if (System.getProperty("lupa.agent") == null) {
                String fetchProblem = "";
                if (agentJar == null || agentJar.isBlank()) {
                    String warning = plainHttpWarning(server);
                    if (warning != null) {
                        warn.accept(warning);
                    }
                    try {
                        agentJar = fetched(server, key);
                    } catch (java.io.IOException failure) {
                        fetchProblem = " (the agent could not be fetched from the server: " + failure.getMessage() + ")";
                    }
                }
                if (agentJar == null || agentJar.isBlank()) {
                    return "Lupa is off: start the application with -javaagent:/path/to/lupa-agent.jar, or set lupa.agent-jar" + fetchProblem;
                }
                String problem = load(agentJar.trim(), mask, port);
                if (problem != null) {
                    return "Lupa is off: " + problem;
                }
            }
            Class<?> agent = ClassLoader.getSystemClassLoader().loadClass("dev.lupa.agent.LupaAgent");
            Method join = agent.getMethod("join", String.class, String.class, String.class);
            return "Lupa: " + join.invoke(null, server, app, key);
        } catch (Throwable failure) {
            return "Lupa is off: " + failure;
        }
    }

    /**
     * A warning when the agent would be fetched over plain http from another machine, where anyone on the
     * way could swap it for their own code, which then runs in this JVM. Null for https, and for a server on
     * this machine (localhost, 127.x.x.x, ::1). Looks at the written address only; no name is looked up.
     */
    static String plainHttpWarning(String server) {
        if (server == null) {
            return null;
        }
        java.net.URI uri;
        try {
            uri = new java.net.URI(server.trim());
        } catch (java.net.URISyntaxException unreadable) {
            return null;
        }
        String host = uri.getHost();
        if (!"http".equalsIgnoreCase(uri.getScheme()) || host == null) {
            return null;
        }
        String name = host.toLowerCase(java.util.Locale.ROOT);
        boolean here = name.equals("localhost") || name.matches("127(\\.\\d{1,3}){3}")
                || name.equals("[::1]") || name.equals("::1") || name.equals("[0:0:0:0:0:0:0:1]");
        if (here) {
            return null;
        }
        return "the agent is fetched from " + host + " over plain http, so anyone between this machine and the server could"
                + " replace it with code that then runs in this application. Use an https:// address for lupa.server.";
    }

    /** The agent as the Lupa server carries it, copied to a file of its own. The starter holds no copy, so it always matches the server. */
    private static String fetched(String server, String key) throws java.io.IOException {
        java.net.URL url = new java.net.URL(server.trim().replaceAll("/+$", "") + "/agent/lupa-agent.jar");
        java.net.HttpURLConnection connection = (java.net.HttpURLConnection) url.openConnection();
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(20000);
        if (key != null && !key.isBlank()) {
            connection.setRequestProperty("X-Lupa-Agent-Key", key);
        }
        int status = connection.getResponseCode();
        if (status != 200) {
            throw new java.io.IOException("it answered " + status);
        }
        java.nio.file.Path copy = java.nio.file.Files.createTempFile("lupa-agent-", ".jar");
        copy.toFile().deleteOnExit();
        try (java.io.InputStream in = connection.getInputStream()) {
            java.nio.file.Files.copy(in, copy, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        return copy.toString();
    }

    /** Loads the agent into this JVM with a short-lived helper process. Answers null when it worked. */
    private static String load(String agentJar, List<String> mask, int port) throws Exception {
        if (!new File(agentJar).isFile()) {
            return "there is no file " + agentJar;
        }
        List<String> command = new ArrayList<>();
        command.add(new File(System.getProperty("java.home"), "bin/java").getPath());
        command.add("-jar");
        command.add(agentJar);
        command.add("attach");
        command.add(Long.toString(ProcessHandle.current().pid()));
        command.add("--quiet");
        if (port > 0) {
            command.add("--port");
            command.add(Integer.toString(port));
        }
        if (mask != null && !mask.isEmpty()) {
            command.add("--mask");
            command.add(String.join(",", mask));
        }
        Process helper = new ProcessBuilder(command).redirectErrorStream(true).start();
        helper.getOutputStream().close();
        String said = new String(helper.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
        if (!helper.waitFor(30, TimeUnit.SECONDS)) {
            helper.destroyForcibly();
            return "loading the agent took too long";
        }
        if (helper.exitValue() != 0 || System.getProperty("lupa.agent") == null) {
            String firstLine = said.isEmpty() ? "no message" : said.lines().findFirst().orElse("");
            return "the agent could not be loaded into the running JVM (" + firstLine
                    + "). A JRE cannot do this; start with -javaagent:" + agentJar + " instead";
        }
        return null;
    }
}
