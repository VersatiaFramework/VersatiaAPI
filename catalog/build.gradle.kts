import com.vanniktech.maven.publish.VersionCatalog

plugins {
    `version-catalog`
    alias(libs.plugins.central.publish)
}

group = "dev.versatia"
val versatiaVersion = providers.gradleProperty("versatiaVersion").get()
version = versatiaVersion

// The shared third-party versions plus the Versatia artifacts at this build's version; see docs/build.md
catalog {
    versionCatalog {
        from(files("../gradle/libs.versions.toml"))
        version("versatia", versatiaVersion)
        library("versatia-api", "dev.versatia", "VersatiaAPI").versionRef("versatia")
        library("versatia-ksp", "dev.versatia", "VersatiaAPI-ksp").versionRef("versatia")
        library("versatia-starter", "dev.versatia", "VersatiaStarter").versionRef("versatia")
        library("versatia-database", "dev.versatia", "VersatiaModule-Database").versionRef("versatia")
        library("versatia-itemviews", "dev.versatia", "VersatiaModule-ItemViews").versionRef("versatia")
    }
}

mavenPublishing {
    configure(VersionCatalog())
    coordinates(project.group.toString(), "VersatiaCatalog", project.version.toString())
    pom {
        name = "VersatiaCatalog"
        description = "Versatia, a Kotlin framework for Paper plugins: the Gradle version catalog of its artifacts and third-party versions."
    }
}
