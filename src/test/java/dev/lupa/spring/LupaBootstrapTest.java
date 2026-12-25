package dev.lupa.spring;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class LupaBootstrapTest {

    private HttpServer server;

    @AfterEach
    void stop() {
        if (server != null) {
            server.stop(0);
        }
    }

    private String serve(int status, byte[] body, AtomicReference<String> keySeen) throws Exception {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/agent/lupa-agent.jar", exchange -> {
            keySeen.set(exchange.getRequestHeaders().getFirst("X-Lupa-Agent-Key"));
            exchange.sendResponseHeaders(status, body.length == 0 ? -1 : body.length);
            if (body.length > 0) {
                exchange.getResponseBody().write(body);
            }
            exchange.close();
        });
        server.start();
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @Test
    void plainHttpToAnotherMachineIsWarnedAbout() {
        String warning = LupaBootstrap.plainHttpWarning("http://lupa.example.com:7400");
        assertNotNull(warning);
        assertTrue(warning.contains("lupa.example.com"), warning);
        assertTrue(warning.contains("https://"), warning);
        assertNotNull(LupaBootstrap.plainHttpWarning("http://192.0.2.10:7400"));
        assertNotNull(LupaBootstrap.plainHttpWarning(" HTTP://Lupa.Example.com "));
    }

    @Test
    void thisMachineAndHttpsAreNotWarnedAbout() {
        assertNull(LupaBootstrap.plainHttpWarning("http://127.0.0.1:7400"));
        assertNull(LupaBootstrap.plainHttpWarning("http://127.0.1.1:7400"));
        assertNull(LupaBootstrap.plainHttpWarning("http://localhost:7400"));
        assertNull(LupaBootstrap.plainHttpWarning("http://[::1]:7400"));
        assertNull(LupaBootstrap.plainHttpWarning("https://lupa.example.com"));
        assertNull(LupaBootstrap.plainHttpWarning("https://127.0.0.1:7400"));
    }

    @Test
    void aNameThatOnlyLooksLocalIsWarnedAbout() {
        assertNotNull(LupaBootstrap.plainHttpWarning("http://127.0.0.1.example.com:7400"));
        assertNotNull(LupaBootstrap.plainHttpWarning("http://localhost.example.com:7400"));
        assertNotNull(LupaBootstrap.plainHttpWarning("http://evil.com#@127.0.0.1"));
    }

    @Test
    void anAddressThatCannotBeReadGivesNoWarning() {
        assertNull(LupaBootstrap.plainHttpWarning(null));
        assertNull(LupaBootstrap.plainHttpWarning(""));
        assertNull(LupaBootstrap.plainHttpWarning("not an address"));
        assertNull(LupaBootstrap.plainHttpWarning("lupa.example.com:7400"));
    }

    @Test
    void withoutAServerLupaIsOff() {
        assertEquals("Lupa is off: lupa.server is not set", LupaBootstrap.start(null, "app", null, null, List.of(), 7070));
        assertEquals("Lupa is off: lupa.server is not set", LupaBootstrap.start("  ", "app", null, null, List.of(), 7070));
    }

    @Test
    void aServerThatRefusesTheAgentIsNamedInTheMessage() throws Exception {
        AtomicReference<String> keySeen = new AtomicReference<>();
        String url = serve(403, new byte[0], keySeen);
        List<String> warnings = new ArrayList<>();
        String said = LupaBootstrap.start(url, "app", "the-key", null, List.of(), 7070, warnings::add);
        assertTrue(said.startsWith("Lupa is off: start the application with -javaagent"), said);
        assertTrue(said.contains("it answered 403"), said);
        assertEquals("the-key", keySeen.get(), "the agent key goes with the request");
        assertTrue(warnings.isEmpty(), "a server on this machine is not warned about: " + warnings);
    }

    @Test
    void aServerThatIsNotThereIsNamedInTheMessage() throws Exception {
        int closedPort;
        try (java.net.ServerSocket socket = new java.net.ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            closedPort = socket.getLocalPort();
        }
        String said = LupaBootstrap.start("http://127.0.0.1:" + closedPort, "app", null, null, List.of(), 7070);
        assertTrue(said.startsWith("Lupa is off:"), said);
        assertTrue(said.contains("could not be fetched"), said);
    }

    @Test
    void theAgentIsFetchedFromTheServerAndTheFailureToLoadItIsSaid() throws Exception {
        AtomicReference<String> keySeen = new AtomicReference<>();
        String url = serve(200, "this is not a jar".getBytes(), keySeen);
        String said = LupaBootstrap.start(url, "app", "k2", null, List.of("iban"), 7070);
        assertEquals("k2", keySeen.get());
        assertTrue(said.startsWith("Lupa is off: the agent could not be loaded into the running JVM"), said);
    }

    @Test
    void anAgentFromTheCommandLineIsNotCalledOff() {
        assertEquals("Lupa is off: lupa.server is not set", LupaBootstrap.start(null, "orders", null, null, null, 0));
        System.setProperty("lupa.agent", "ready");
        try {
            String said = LupaBootstrap.start(null, "orders", null, null, null, 0);
            assertFalse(said.contains("off"), said);
            assertTrue(said.contains("-javaagent"), said);
        } finally {
            System.clearProperty("lupa.agent");
        }
    }

    @Test
    void aMissingAgentFileIsNamed() {
        String said = LupaBootstrap.start("http://127.0.0.1:1", "app", null, "/no/such/lupa-agent.jar", List.of(), 7070);
        assertEquals("Lupa is off: there is no file /no/such/lupa-agent.jar", said);
    }

    @Test
    void theWarningIsGivenWhenTheAgentWouldBeFetchedOverPlainHttpFromAnotherMachine() {
        // 192.0.2.1 is reserved for documentation and answers nobody, so the fetch fails; only the warning matters here.
        List<String> warnings = new ArrayList<>();
        String said = LupaBootstrap.start("http://192.0.2.1:7400", "app", null, null, List.of(), 7070, warnings::add);
        assertEquals(1, warnings.size(), warnings.toString());
        assertTrue(warnings.get(0).contains("192.0.2.1"), warnings.get(0));
        assertTrue(said.startsWith("Lupa is off:"), said);
    }

    @Test
    void noWarningWhenTheAgentComesFromAFileOnThisMachine() {
        List<String> warnings = new ArrayList<>();
        LupaBootstrap.start("http://192.0.2.1:7400", "app", null, "/no/such/lupa-agent.jar", List.of(), 7070, warnings::add);
        assertFalse(warnings.stream().anyMatch(w -> w.contains("plain http")), warnings.toString());
    }
}
