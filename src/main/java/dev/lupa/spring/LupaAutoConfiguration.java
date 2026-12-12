package dev.lupa.spring;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationListener;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;

/** Connects the application to a Lupa server once it has started. */
@AutoConfiguration
@EnableConfigurationProperties(LupaProperties.class)
@ConditionalOnProperty(prefix = "lupa", name = "enabled", havingValue = "true", matchIfMissing = true)
public class LupaAutoConfiguration {

    @Bean
    public Connector lupaConnector(LupaProperties properties, Environment environment) {
        return new Connector(properties, environment);
    }

    /** Adds the filter that keeps bodies, only in a servlet web application and only when asked for. */
    @org.springframework.context.annotation.Configuration(proxyBeanMethods = false)
    @org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication(type = org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication.Type.SERVLET)
    @org.springframework.boot.autoconfigure.condition.ConditionalOnClass(name = {"jakarta.servlet.Filter", "org.springframework.web.util.ContentCachingRequestWrapper"})
    @ConditionalOnProperty(prefix = "lupa.capture", name = "bodies", havingValue = "true")
    static class Bodies {
        @Bean
        org.springframework.boot.web.servlet.FilterRegistrationBean<LupaBodyFilter> lupaBodyFilter() {
            org.springframework.boot.web.servlet.FilterRegistrationBean<LupaBodyFilter> registration =
                    new org.springframework.boot.web.servlet.FilterRegistrationBean<>(new LupaBodyFilter());
            registration.setOrder(org.springframework.core.Ordered.HIGHEST_PRECEDENCE + 10);
            registration.setName("lupaBodyFilter");
            return registration;
        }
    }

    /** Runs after startup and off the main thread, so it can neither slow nor stop the application. */
    public static class Connector implements ApplicationListener<ApplicationReadyEvent> {

        private static final Log LOG = LogFactory.getLog(Connector.class);
        private final LupaProperties properties;
        private final Environment environment;

        Connector(LupaProperties properties, Environment environment) {
            this.properties = properties;
            this.environment = environment;
        }

        @Override
        public void onApplicationEvent(ApplicationReadyEvent event) {
            String app = properties.getApp() != null && !properties.getApp().isBlank()
                    ? properties.getApp() : environment.getProperty("spring.application.name", "app");
            Thread worker = new Thread(() -> LOG.info(LupaBootstrap.start(properties.getServer(), app,
                    properties.getKey(), properties.getAgentJar(), properties.getMask(), properties.getPort(),
                    warning -> LOG.warn("Lupa: " + warning))),
                    "lupa-starter");
            worker.setDaemon(true);
            worker.start();
        }
    }
}
