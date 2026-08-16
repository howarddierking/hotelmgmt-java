rootProject.name = "hotel"

dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
}

include(
    ":hotel-core",
    ":hotel-persistence",
    ":hotel-api",
    ":hotel-integration",
    ":hotel-app",
)

// Keep the JVM modules under modules/ so the repository root stays readable
// alongside ui/, infra/ and docs/.
for (project in rootProject.children) {
    project.projectDir = file("modules/${project.name}")
}
