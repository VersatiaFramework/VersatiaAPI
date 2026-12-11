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
    archivesName = "VersatiaAPI-ksp"
}

// Runs inside the plugin author's compiler, never on the server; see docs/build.md
dependencies {
    implementation(project(":api"))
    implementation(libs.ksp.api)
    implementation(libs.kotlinpoet.core)
    implementation(libs.kotlinpoet.ksp)

    testImplementation(kotlin("test"))
    testImplementation(libs.kctfork.ksp)
    // Sample plugin sources compiled in tests extend JavaPlugin
    testImplementation(libs.paper.api)
    testRuntimeOnly(libs.junit.platform.launcher)
}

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
}

// Maven Central requires a javadoc JAR; the documentation is on versatia.dev, so it is empty
mavenPublishing {
    configure(KotlinJvm(javadocJar = JavadocJar.Empty(), sourcesJar = SourcesJar.Sources()))
    coordinates(project.group.toString(), "VersatiaAPI-ksp", project.version.toString())
    pom {
        name = "VersatiaAPI-ksp"
        description = "Versatia, a Kotlin framework for Paper plugins: the KSP processor that checks a plugin and generates its descriptor."
    }
}
