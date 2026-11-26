plugins {
    id("dev.kikugie.stonecutter")
}
stonecutter active "1.21.4"

// gradlew distAll -> ../dist/builds/rclient-<version>.jar for every version
tasks.register("distAll") {
    group = "rclient"
    dependsOn(stonecutter.tasks.names("dist"))
}
