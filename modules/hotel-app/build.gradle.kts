plugins {
    application
}

/*
 * Composition root. The only module that knows every other module exists, and the only
 * place where interfaces are bound to implementations.
 */
dependencies {
    implementation(project(":hotel-core"))
    implementation(project(":hotel-persistence"))
    implementation(project(":hotel-api"))
    implementation(project(":hotel-integration"))

    // Axon Server connector — the DCB-capable event store.
    // Licensed under the AxonIQ Terms of Service, not Apache-2.0.
    // See docs/adr/0004-axon-server-event-store.md
    implementation(libs.axoniq.server.connector)
    runtimeOnly(libs.protobuf.java)

    // Tracing: the OpenTelemetry API is used directly by our SpanFactory. The SDK itself is
    // supplied at runtime by the java agent below.
    implementation(platform(libs.otel.bom))
    implementation(libs.otel.api)
    implementation(libs.otel.context)

    implementation(libs.jackson.databind)
    runtimeOnly(libs.logback.classic)

    testImplementation(libs.axon.test)
    testImplementation(libs.otel.sdk.trace)
    testImplementation(libs.otel.sdk.testing)
    testImplementation(libs.awaitility)
}

application {
    mainClass.set("com.hotel.app.HotelApplication")
}

/**
 * The OpenTelemetry java agent auto-instruments Jetty, JDBC, Kafka and gRPC. Axon's own
 * spans come from the SpanFactory in `com.hotel.app.observability`; the two share a trace
 * because both go through the global OpenTelemetry instance the agent installs.
 */
val otelAgent: Configuration = configurations.create("otelAgent")

/*
 * Loaded into the agent, not onto the application classpath: it customises the agent's own SDK so
 * that only traces a slice started are kept (INV-10). See modules/hotel-otel-extension.
 */
val otelExtension: Configuration = configurations.create("otelExtension") {
    isTransitive = false
}

dependencies {
    otelAgent(libs.otel.javaagent)
    otelExtension(project(":hotel-otel-extension"))
}

val otelAgentJar = otelAgent.elements.map { it.single().asFile.absolutePath }
val otelExtensionJar = otelExtension.elements.map { it.single().asFile.absolutePath }

tasks.named<JavaExec>("run") {
    // Opt out with: ./gradlew :hotel-app:run -PnoOtelAgent
    if (!project.hasProperty("noOtelAgent")) {
        inputs.files(otelExtension)
        jvmArgumentProviders.add(CommandLineArgumentProvider {
            listOf(
                "-javaagent:${otelAgentJar.get()}",
                "-Dotel.javaagent.extensions=${otelExtensionJar.get()}",
            )
        })
    }

    // Defaults for the local docker-compose stack; any real environment variable wins.
    val otelDefaults = mapOf(
        "OTEL_SERVICE_NAME" to "hotel-app",
        "OTEL_EXPORTER_OTLP_ENDPOINT" to "http://localhost:4317",
        "OTEL_EXPORTER_OTLP_PROTOCOL" to "grpc",
        "OTEL_TRACES_EXPORTER" to "otlp",
        "OTEL_METRICS_EXPORTER" to "otlp",
        "OTEL_LOGS_EXPORTER" to "otlp",
        "OTEL_METRIC_EXPORT_INTERVAL" to "5000",
        "OTEL_RESOURCE_ATTRIBUTES" to "service.namespace=hotel,deployment.environment=local",
    )
    otelDefaults.forEach { (key, value) ->
        environment(key, System.getenv(key) ?: value)
    }

    standardInput = System.`in`
}
