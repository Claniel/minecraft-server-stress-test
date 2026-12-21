plugins {
    id("io.papermc.paperweight.userdev")
}

val devBundle26_3 = providers.gradleProperty("devBundle26_3").get()

dependencies {
    paperweight.paperDevBundle(devBundle26_3)
    compileOnly(project(":bridge"))
}

// Paper runs with Mojang names since 1.20.5, so the jar is used as compiled.
paperweight.reobfArtifactConfiguration = io.papermc.paperweight.userdev.ReobfArtifactConfiguration.MOJANG_PRODUCTION

// The code shared by every version lives in nms/shared. Each module compiles
// its own copy in its own package, next to a small Compat class for the parts
// that differ.
val sharedSources = tasks.register<Copy>("sharedSources") {
    from(rootProject.file("nms/shared/src/main/java"))
    into(layout.buildDirectory.dir("generated/shared"))
    filter { line: String -> line.replace("stresstest.nms.shared", "stresstest.nms.v26_3") }
    eachFile { path = path.replace("/nms/shared/", "/nms/v26_3/") }
    includeEmptyDirs = false
}

sourceSets.main {
    java.srcDir(sharedSources)
}

tasks.withType<JavaCompile>().configureEach {
    options.compilerArgs.remove("-Werror")
    // Minecraft 26.x needs Java 25.
    options.release.set(25)
}
