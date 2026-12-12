package dev.lupa.spring;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class LupaPropertiesTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(LupaAutoConfiguration.class));

    @Test
    void theDefaultsAreSafe() {
        LupaProperties properties = new LupaProperties();
        assertTrue(properties.isEnabled());
        assertNull(properties.getServer());
        assertNull(properties.getAgentJar());
        assertTrue(properties.getMask().isEmpty());
        assertFalse(properties.getCapture().isBodies(), "bodies are kept only when asked for");
        assertEquals(7070, properties.getPort());
    }

    @Test
    void settingsAreReadFromTheLupaPrefix() {
        runner.withPropertyValues("lupa.server=https://lupa.example.com", "lupa.app=orders", "lupa.key=abc",
                        "lupa.agent-jar=/opt/lupa-agent.jar", "lupa.mask=iban,token", "lupa.port=7099", "lupa.capture.bodies=true")
                .run(context -> {
                    LupaProperties properties = context.getBean(LupaProperties.class);
                    assertEquals("https://lupa.example.com", properties.getServer());
                    assertEquals("orders", properties.getApp());
                    assertEquals("abc", properties.getKey());
                    assertEquals("/opt/lupa-agent.jar", properties.getAgentJar());
                    assertEquals(java.util.List.of("iban", "token"), properties.getMask());
                    assertEquals(7099, properties.getPort());
                    assertTrue(properties.getCapture().isBodies());
                });
    }

    @Test
    void lupaIsOnByDefault() {
        runner.run(context -> assertTrue(context.containsBean("lupaConnector")));
    }

    @Test
    void enabledFalseSwitchesLupaOffEntirely() {
        runner.withPropertyValues("lupa.enabled=false", "lupa.server=https://lupa.example.com").run(context -> {
            assertFalse(context.containsBean("lupaConnector"));
            assertTrue(context.getBeansOfType(LupaProperties.class).isEmpty());
        });
    }
}
