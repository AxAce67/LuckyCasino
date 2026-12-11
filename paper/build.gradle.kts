plugins {
    id("xyz.jpenilla.run-paper") version "3.1.0"
}

repositories {
    maven("https://jitpack.io") { content { includeGroup("com.github.MilkBowl") } }
    maven("https://repo.extendedclip.com/releases/") { content { includeGroup("me.clip") } }
}

dependencies {
    // Oldest supported API: 1.21.4 brought string custom_model_data for the pictures; 1.21.8 matches Ballast Economy.
    compileOnly("io.papermc.paper:paper-api:1.21.8-R0.1-SNAPSHOT")
    // Money goes through Vault (Ballast Economy, EssentialsX and others provide it).
    compileOnly("com.github.MilkBowl:VaultAPI:1.7.1") { isTransitive = false }
    // Optional: placeholders for scoreboards and other plugins.
    compileOnly("me.clip:placeholderapi:2.12.3") { isTransitive = false }
    implementation(project(":core"))
}

tasks {
    jar {
        archiveFileName = "LuckyCasino-${project.version}.jar"
        dependsOn(":core:classes")
        from(project(":core").the<SourceSetContainer>()["main"].output)
    }

    processResources {
        val props = mapOf("version" to project.version)
        inputs.properties(props)
        filesMatching("plugin.yml") {
            expand(props)
        }
    }

    runServer {
        minecraftVersion("1.21.8")
    }
}
