/*
 * The domain. Vertical slices built on Axon Framework 5 with Dynamic
 * Consistency Boundaries.
 *
 * ARCHITECTURAL RULE: this module must never depend on HTTP, Kafka, JDBC or any
 * other delivery/infrastructure technology. It declares *ports* (interfaces) for
 * anything it needs from the outside world; adapters live in hotel-persistence,
 * hotel-api and hotel-integration.
 */
dependencies {
    api(platform(libs.axon.bom))
    api(libs.bundles.axon.core)

    implementation(libs.jakarta.annotation)

    testImplementation(libs.axon.test)
    testImplementation(libs.awaitility)
}
