package dev.lupa.spring;

import java.io.File;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Brings the Lupa agent into this JVM, if it is not here yet, and connects it to a Lupa server.
 * Uses nothing but the JDK, so it can be tried without Spring.
 *
 * <p>Two ways in. If the application was started with {@code -javaagent:lupa-agent.jar}, the agent
 * is already here and only needs the server address. Otherwise the agent is loaded into the running
 * JVM, from the path given or else from the copy that travels inside the starter's own jar; that
 * needs a full JDK, not a JRE.
 */
public final class LupaBootstrap {

    private LupaBootstrap() {
    }

    /** Answers one sentence for the log. Never throws: the application must not suffer from this. */
    public static String start(String server, String app, String key, String agentJar, List<String> mask, int port) {
        try {
            if (server == null || server.isBlank()) {
                return "Lupa is off: lupa.server is not set";
            }
            if (System.getProperty("lupa.agent") == null) {
                if (agentJar == null || agentJar.isBlank()) {
                    agentJar = bundled();
                }
                if (agentJar == null) {
                    return "Lupa is off: start the application with -javaagent:/path/to/lupa-agent.jar, or set lupa.agent-jar";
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

    /** The agent that travels inside the starter's jar, copied to a file of its own; null if there is none. */
    private static String bundled() throws java.io.IOException {
        try (java.io.InputStream in = LupaBootstrap.class.getResourceAsStream("/META-INF/lupa/lupa-agent.jar")) {
            if (in == null) {
                return null;
            }
            java.nio.file.Path copy = java.nio.file.Files.createTempFile("lupa-agent-", ".jar");
            copy.toFile().deleteOnExit();
            java.nio.file.Files.copy(in, copy, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            return copy.toString();
        }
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
