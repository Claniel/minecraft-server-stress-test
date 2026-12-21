plugins {
    id("io.papermc.paperweight.userdev")
}

val devBundle1_21_11 = providers.gradleProperty("devBundle1_21_11").get()

dependencies {
    paperweight.paperDevBundle(devBundle1_21_11)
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
    filter { line: String -> line.replace("stresstest.nms.shared", "stresstest.nms.v1_21_11") }
    eachFile { path = path.replace("/nms/shared/", "/nms/v1_21_11/") }
    includeEmptyDirs = false
}

sourceSets.main {
    java.srcDir(sharedSources)
}

tasks.withType<JavaCompile>().configureEach {
    options.compilerArgs.remove("-Werror")
}
