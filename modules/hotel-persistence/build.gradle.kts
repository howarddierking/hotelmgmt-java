/*
 * Storage adapters for the read side: JDBC implementations of the repository ports
 * declared in hotel-core, the connection pool, schema migrations, and the tracking
 * token store used by streaming event processors.
 *
 * Note that the *event* store is not here — that is Axon Server, reached through the
 * connector configured in hotel-app.
 */
dependencies {
    api(project(":hotel-core"))

    implementation(libs.postgresql)
    implementation(libs.hikari)
    implementation(libs.flyway.core)
    runtimeOnly(libs.flyway.postgresql)
}
