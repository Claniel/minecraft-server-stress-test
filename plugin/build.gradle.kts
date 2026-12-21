val paperApi = providers.gradleProperty("paperApi").get()

// Local builds can skip the server internals: -PskipNms builds and tests
// everything else without the paperweight setup (which needs about 4 GB of RAM).
val skipNms = providers.gradleProperty("skipNms").isPresent

val bundled = configurations.create("bundled") {
    isTransitive = false
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:$paperApi")
    compileOnly("me.lucko:spark-api:0.1-SNAPSHOT")
    compileOnly(project(":bridge"))

    testImplementation("io.papermc.paper:paper-api:$paperApi")
    testImplementation(project(":bridge"))
    testImplementation(platform("org.junit:junit-bom:5.13.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")

    bundled(project(":bridge"))
    if (!skipNms) {
        // The Mojang mapped jars: Paper runs with Mojang names, so nothing is remapped.
        bundled(project(":nms:v1_21_11", configuration = "runtimeElements"))
        bundled(project(":nms:v26_3", configuration = "runtimeElements"))
    }
}

tasks.processResources {
    val props = mapOf("version" to project.version)
    inputs.properties(props)
    filteringCharset = "UTF-8"
    filesMatching("plugin.yml") {
        expand(props)
    }
}

tasks.jar {
    archiveBaseName.set("ServerStressTest")
    archiveVersion.set(project.version.toString())
    dependsOn(bundled)
    from({ bundled.map { if (it.isDirectory) it else zipTree(it) } }) {
        exclude("META-INF/MANIFEST.MF")
    }
    manifest {
        // The plugin is compiled against Mojang names. Tells Paper not to remap it.
        attributes("paperweight-mappings-namespace" to "mojang")
    }
}

tasks.test {
    useJUnitPlatform()
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}
