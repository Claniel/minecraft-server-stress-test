plugins {
    java
    id("io.papermc.paperweight.userdev") version "2.0.0-beta.24" apply false
}

allprojects {
    group = "io.github.claniel.stresstest"
    version = rootProject.version
}

subprojects {
    apply(plugin = "java")

    repositories {
        mavenCentral()
        maven("https://repo.papermc.io/repository/maven-public/")
        maven("https://repo.lucko.me/")
    }

    // One JDK (25) builds everything. Code for Minecraft 1.21.11 targets Java 21.
    extensions.configure<JavaPluginExtension> {
        toolchain.languageVersion.set(JavaLanguageVersion.of(25))
    }

    tasks.withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
        options.release.set(21)
        options.compilerArgs.addAll(listOf("-Xlint:all,-processing,-serial,-classfile,-options", "-Werror"))
    }
}
