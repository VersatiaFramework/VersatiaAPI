import com.vanniktech.maven.publish.MavenPublishBaseExtension

plugins {
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.central.publish) apply false
}

// Maven Central and the POM metadata it requires of every artifact; name and description are each module's
subprojects {
    plugins.withId("com.vanniktech.maven.publish") {
        configure<MavenPublishBaseExtension> {
            publishToMavenCentral()
            // A release must be signed; without a configured key, as in CI, publications stay unsigned
            if (providers.gradleProperty("signing.keyId").isPresent) signAllPublications()
            pom {
                url = "https://versatia.dev"
                licenses {
                    license {
                        name = "Apache License, Version 2.0"
                        url = "https://www.apache.org/licenses/LICENSE-2.0.txt"
                    }
                }
                developers {
                    developer {
                        id = "PolakMarcin"
                        name = "Marcin Polak"
                        url = "https://github.com/PolakMarcin"
                    }
                }
                scm {
                    url = "https://github.com/VersatiaFramework/VersatiaAPI"
                    connection = "scm:git:https://github.com/VersatiaFramework/VersatiaAPI.git"
                    developerConnection = "scm:git:ssh://git@github.com/VersatiaFramework/VersatiaAPI.git"
                }
            }
        }
    }
}
