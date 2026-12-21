val paperApi = providers.gradleProperty("paperApi").get()

dependencies {
    compileOnly("io.papermc.paper:paper-api:$paperApi")
}
