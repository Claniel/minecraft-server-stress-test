plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

rootProject.name = "minecraft-server-stress-test"

include("bridge", "plugin", "nms:v1_21_11", "nms:v26_3")
