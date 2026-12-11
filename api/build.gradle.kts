import com.vanniktech.maven.publish.JavadocJar
import com.vanniktech.maven.publish.KotlinJvm
import com.vanniktech.maven.publish.SourcesJar
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    kotlin("jvm")
    `java-library`
    alias(libs.plugins.central.publish)
}

group = "dev.versatia"
version = providers.gradleProperty("versatiaVersion").get()

base {
    archivesName = "VersatiaAPI"
}

// Exported to consumers' compile classpath; see docs/build.md
dependencies {
    compileOnlyApi(libs.paper.api)
    api(kotlin("stdlib"))
    api(kotlin("reflect"))
    // Exported like kotlin-stdlib and pinned: plugins run against VersatiaCore's copy, and inline functions compile references to its internals; see docs/build.md
    api(libs.kotlinx.coroutines.core) { version { strictly(libs.versions.coroutines.get()) } }
    constraints {
        api(libs.kotlinx.coroutines.core.jvm) { version { strictly(libs.versions.coroutines.get()) } }
    }

    testImplementation(kotlin("test"))
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.paper.api)
    testRuntimeOnly(libs.junit.platform.launcher)
}

// Paper 26.3 requires Java 25
java {
    sourceCompatibility = JavaVersion.VERSION_25
    targetCompatibility = JavaVersion.VERSION_25
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_25
        // Framework code may use the plumbing marked @VersatiaInternalApi; see docs/api.md of VersatiaAPI
        optIn.add("dev.versatia.VersatiaInternalApi")
    }
}

tasks.test {
    useJUnitPlatform()
    // Read through ${env:VERSATIA_TEST_SECRET} by the tests of secrets
    environment("VERSATIA_TEST_SECRET", "from-the-environment")
}

// Maven Central requires a javadoc JAR; the documentation is on versatia.dev, so it is empty
mavenPublishing {
    configure(KotlinJvm(javadocJar = JavadocJar.Empty(), sourcesJar = SourcesJar.Sources()))
    coordinates(project.group.toString(), "VersatiaAPI", project.version.toString())
    pom {
        name = "VersatiaAPI"
        description = "Versatia, a Kotlin framework for Paper plugins: the API plugins compile against."
    }
}
