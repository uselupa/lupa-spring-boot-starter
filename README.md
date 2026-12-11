# Lupa — Spring Boot starter

Connects a Spring Boot 3 application to a Lupa server from its own configuration. The agent jar travels inside the starter, so an application needs one dependency and no extra file. Artifact: `dev.lupa:lupa-spring-boot-starter:0.18.0`.

Build (needs `dev.lupa:lupa-agent` and its dependency `lupa-protocol` installed locally: run `mvn -B install -DskipTests` in [lupa-protocol](https://github.com/lupa-dev/lupa-protocol), then in [lupa-agent-java](https://github.com/lupa-dev/lupa-agent-java)):

    mvn -B verify

Part of [Lupa](https://github.com/lupa-dev/lupa).
