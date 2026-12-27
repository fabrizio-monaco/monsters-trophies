plugins { java }

group = "dev.monsterstrophies"
version = "1.0.0"

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:26.3.build.278-stable")
    testImplementation("io.papermc.paper:paper-api:26.3.build.278-stable")
    testImplementation(platform("org.junit:junit-bom:5.13.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

java { toolchain.languageVersion = JavaLanguageVersion.of(25) }

tasks {
    withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
        options.release = 25
        options.compilerArgs.add("-Xlint:deprecation,removal")
    }
    processResources {
        val v = project.version.toString()
        inputs.property("version", v)
        filesMatching("paper-plugin.yml") { expand("version" to v) }
    }
    test { useJUnitPlatform() }
}
