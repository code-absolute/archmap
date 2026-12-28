plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    application
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(project(":model"))
    implementation(project(":analyzer"))
    implementation(libs.clikt)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kaml)

    testImplementation(libs.junit.jupiter)
    testImplementation(libs.assertj.core)
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

application {
    mainClass.set("archmap.cli.MainKt")
    applicationName = "archmap"
}

val viewerRoot = rootProject.projectDir.resolve("viewer")

val buildViewer by tasks.registering(Exec::class) {
    workingDir(viewerRoot)
    commandLine("sh", "-c", "npm ci && npm run build")
}

val copyViewerTemplate by tasks.registering(Copy::class) {
    dependsOn(buildViewer)
    from(viewerRoot.resolve("dist/index.html"))
    into("build/resources/main/archmap")
    rename { "viewer-template.html" }
}

tasks.named("jar") {
    dependsOn(copyViewerTemplate)
}

tasks.test {
    useJUnitPlatform()
}
