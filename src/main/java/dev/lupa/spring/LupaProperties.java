package dev.lupa.spring;

import java.util.ArrayList;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Settings under {@code lupa.} in application.properties or application.yml. */
@ConfigurationProperties(prefix = "lupa")
public class LupaProperties {

    /** Set to false to switch Lupa off without removing the dependency. */
    private boolean enabled = true;
    /** Address of the Lupa server, for example https://lupa.internal:7400. Nothing happens without it. */
    private String server;
    /** Name this application is shown under. Defaults to spring.application.name. */
    private String app;
    /** The agent key the server was started with. Falls back to the LUPA_AGENT_KEY environment variable. */
    private String key;
    /** Path of lupa-agent.jar. Needed only when the application is not started with -javaagent. */
    private String agentJar;
    /** Extra names whose values are never shown. Used only when the starter loads the agent itself. */
    private List<String> mask = new ArrayList<>();
    /** Keep request and response bodies, masked, with the stored requests. Off until it is switched on. */
    private Capture capture = new Capture();
    /** Port of the agent's local control endpoint. Used only when the starter loads the agent itself. */
    private int port = 7070;

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public String getServer() { return server; }
    public void setServer(String server) { this.server = server; }
    public String getApp() { return app; }
    public void setApp(String app) { this.app = app; }
    public String getKey() { return key; }
    public void setKey(String key) { this.key = key; }
    public String getAgentJar() { return agentJar; }
    public void setAgentJar(String agentJar) { this.agentJar = agentJar; }
    public List<String> getMask() { return mask; }
    public void setMask(List<String> mask) { this.mask = mask; }
    public Capture getCapture() { return capture; }
    public void setCapture(Capture capture) { this.capture = capture; }

    public static class Capture {
        private boolean bodies;
        public boolean isBodies() { return bodies; }
        public void setBodies(boolean bodies) { this.bodies = bodies; }
    }

    public int getPort() { return port; }
    public void setPort(int port) { this.port = port; }
}
