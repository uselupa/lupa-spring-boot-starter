package check;

import java.util.List;

import dev.lupa.spring.LupaBootstrap;

/** Runs the demo the way a Spring application would run with the starter, but without Spring. */
public final class StarterCheck {

    public static void main(String[] args) throws Exception {
        String agentJar = args.length > 1 ? args[1] : null;
        System.out.println("STARTER " + LupaBootstrap.start(args[0], "orders", System.getProperty("check.key"), agentJar, List.of("iban"), 7090));
        demo.DemoApp.main(new String[0]);
    }
}
