import org.jetbrains.grammarkit.tasks.GenerateLexerTask
import org.jetbrains.grammarkit.tasks.GenerateParserTask
import org.jetbrains.intellij.platform.gradle.TestFrameworkType
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

fun config(name: String) = project.findProperty(name).toString()

repositories {
    mavenCentral()

    intellijPlatform {
        defaultRepositories()
    }
}

plugins {
    java
// https://plugins.jetbrains.com/docs/intellij/using-kotlin.html#kotlin-standard-library
    alias(libs.plugins.kotlin) // Kotlin support
    alias(libs.plugins.intelliJPlatform) // IntelliJ Platform Gradle Plugin
    alias(libs.plugins.grammarKit)
}

group = config("group")
version = config("version")

dependencies {
    implementation(project(":directive-catalog"))
    implementation(project(":analytics"))
    testImplementation(libs.junit)
    testImplementation("org.opentest4j:opentest4j:1.3.0")
    testImplementation("net.java.dev.jna:jna:5.19.1")

    intellijPlatform {
        create(config("platformType"), config("platformVersion")) {
            useCache.set(true)
        }
        val plugins = providers.gradleProperty("plugins").map { it.split(',') }
        if (plugins.isPresent && plugins.get().isNotEmpty()) {
            compatiblePlugins(plugins)
        }
        val platformBundledPlugins = providers.gradleProperty("platformBundledPlugins").map { it.split(',') }
        if (platformBundledPlugins.isPresent && platformBundledPlugins.get().isNotEmpty()) {
            bundledPlugins(platformBundledPlugins)
        }

        pluginVerifier()
        zipSigner()
        testFramework(TestFrameworkType.Platform)
    }
}

intellijPlatform {
    pluginConfiguration {
        name.set(config("pluginName"))
        version.set(project.version.toString())

        ideaVersion {
            sinceBuild.set(config("platformSinceBuild"))
            untilBuild.set(provider { null })
        }
    }

    buildSearchableOptions = false

    pluginVerification.ides {
        recommended()
    }

    publishing {
        try {
            token.set(file("token.txt").readLines()[0])
        } catch (_: Exception) {
            println("No token.txt found")
        }
        channels.set(listOf(config("publishChannel")))
    }
}

tasks {
    config("jvmVersion").let {
        withType<JavaCompile> {
            sourceCompatibility = it
            targetCompatibility = it
        }
        withType<KotlinCompile> {
            compilerOptions.jvmTarget.set(JvmTarget.fromTarget(it))
        }
    }

    wrapper {
        distributionType = Wrapper.DistributionType.ALL
        gradleVersion = config("gradleVersion")
    }

    test {
        useJUnit()

        maxHeapSize = "1G"

        // Fix JNA library version conflict on macOS
        // Known issue with IntelliJ Platform 2025.2.x on macOS
        // See: https://youtrack.jetbrains.com/issue/IDEA-364535
        jvmArgs("-Djna.nosys=true")
    }

    val generateNginxLexer = register<GenerateLexerTask>("generateNginxLexer") {
        sourceFile.set(file("src/main/kotlin/dev/meanmail/Nginx.flex"))
        targetOutputDir.set(file("src/main/java/dev/meanmail"))
        purgeOldFiles.set(false)
    }

    val generateNginxParser = register<GenerateParserTask>("generateNginxParser") {
        sourceFile.set(file("src/main/kotlin/dev/meanmail/Nginx.bnf"))
        targetRootOutputDir.set(file("src/main/java"))
        pathToParser.set("src/main/java/dev/meanmail/psi/parser/NginxParser.java")
        pathToPsiRoot.set("src/main/java")
        purgeOldFiles.set(false)
        outputs.upToDateWhen { false }
    }

    withType<JavaCompile> {
        dependsOn(generateNginxLexer, generateNginxParser)
    }
    withType<KotlinCompile> {
        dependsOn(generateNginxLexer, generateNginxParser)
    }
}
