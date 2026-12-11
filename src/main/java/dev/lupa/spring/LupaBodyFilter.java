package dev.lupa.spring;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingRequestWrapper;
import org.springframework.web.util.ContentCachingResponseWrapper;

/**
 * Lets Lupa keep the bodies of requests and responses. Spring's own caching wrappers copy what the
 * application reads and writes, so the application behaves exactly as before; the copies are handed
 * to the agent, which masks sensitive values before anything leaves the machine. Switched on with
 * {@code lupa.capture.bodies=true}; off by default.
 */
final class LupaBodyFilter extends OncePerRequestFilter {

    private static final int LIMIT = 32 * 1024;
    private static final Method DEFER = agentMethod("defer");
    private static final Method FINISH = agentMethod("finish", String.class, String.class, String.class, String.class);

    private static Method agentMethod(String name, Class<?>... types) {
        try {
            return ClassLoader.getSystemClassLoader().loadClass("dev.lupa.agent.RequestHook").getMethod(name, types);
        } catch (Throwable absent) {
            return null; // no agent in this JVM: bodies are not taken
        }
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return DEFER == null || FINISH == null;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        ContentCachingRequestWrapper in = new ContentCachingRequestWrapper(request, LIMIT);
        ContentCachingResponseWrapper out = new ContentCachingResponseWrapper(response);
        try {
            DEFER.invoke(null);
        } catch (Throwable ignored) {
                // the request goes on without bodies
        }
        try {
            chain.doFilter(in, out);
        } finally {
            try {
                FINISH.invoke(null, text(in.getContentAsByteArray(), in.getContentType(), in.getCharacterEncoding()), in.getContentType(),
                        text(out.getContentAsByteArray(), out.getContentType(), out.getCharacterEncoding()), out.getContentType());
            } catch (Throwable ignored) {
                // the request goes on without bodies
            }
            out.copyBodyToResponse();
        }
    }

    /** The body as text, or null for something that is not text (a file, an image). */
    private static String text(byte[] body, String type, String encoding) {
        if (body == null || body.length == 0) {
            return null;
        }
        String lower = type == null ? "" : type.toLowerCase();
        if (!(lower.contains("json") || lower.contains("xml") || lower.startsWith("text/") || lower.contains("x-www-form-urlencoded"))) {
            return null;
        }
        Charset charset = StandardCharsets.UTF_8;
        try {
            if (encoding != null) {
                charset = Charset.forName(encoding);
            }
        } catch (RuntimeException unknown) {
            // UTF-8
        }
        return new String(body, 0, Math.min(body.length, LIMIT), charset);
    }
}
