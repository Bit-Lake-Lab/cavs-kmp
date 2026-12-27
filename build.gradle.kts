import org.gradle.api.publish.maven.tasks.AbstractPublishToMaven
import org.gradle.plugins.signing.Sign
import org.gradle.plugins.signing.SigningExtension

plugins {
    alias(libs.plugins.androidLibrary) apply false
    alias(libs.plugins.kotlinMultiplatform) apply false
    alias(libs.plugins.kotlinSerialization) apply false
    alias(libs.plugins.composeMultiplatform) apply false
    alias(libs.plugins.composeCompiler) apply false
    alias(libs.plugins.dokka)
}

allprojects {
    group = providers.gradleProperty("GROUP").get()
    version = providers.gradleProperty("VERSION_NAME").get()
}

/** owner/name of the GitHub repository (gradle.properties). */
val githubRepo = providers.gradleProperty("cavs.github.repo").get()
val repoUrl = "https://github.com/$githubRepo"

// iOS tests run on one simulator, already booted and shared with other work: the one
// named by cavs.ios.simulator. It is neither booted nor shut down here.
subprojects {
    tasks.withType<org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeSimulatorTest>().configureEach {
        device.set(providers.gradleProperty("cavs.ios.simulator").orElse("iag-iPhone"))
        standalone.set(false)
    }
}

// API reference: `./gradlew dokkaGenerate` writes build/dokka/html for every module.
dependencies {
    subprojects.forEach { dokka(it) }
}

dokka {
    moduleName.set("cavs-kmp")
    dokkaPublications.html {
        includes.from("docs/dokka-root.md")
    }
}

subprojects {
    plugins.withId("org.jetbrains.dokka") {
        extensions.configure<org.jetbrains.dokka.gradle.DokkaExtension> {
            dokkaSourceSets.configureEach {
                reportUndocumented.set(true)
                if (file("Module.md").isFile) includes.from("Module.md")
                // Implementation details, public only for JNI: not part of the API.
                perPackageOption {
                    matchingRegex.set(""".*\.internal(\..*)?""")
                    suppress.set(true)
                }
                sourceLink {
                    localDirectory.set(file("src"))
                    remoteUrl("$repoUrl/tree/main/${project.projectDir.name}/src")
                    remoteLineSuffix.set("#L")
                }
            }
        }
    }
}

// Publishing. Every module publishes to:
// - GitHubPackages: this repository's GitHub Packages (gpr.user / gpr.key, or GITHUB_ACTOR /
//   GITHUB_TOKEN);
// - mavenLocal, with publishToMavenLocal;
// - CentralBundle: a directory under build/ that `./gradlew centralBundle` zips into a bundle
//   for the Maven Central Portal (signed; see docs/PUBLISHING.md). Nothing is uploaded.
// The POM carries what Maven Central requires. Signing happens only when a key is given
// (signingInMemoryKey, or cavs.signing.gpg=true for the gpg agent): no key is in this
// repository.
val centralBundleDir = layout.buildDirectory.dir("central-bundle")

val cleanCentralBundle = tasks.register<Delete>("cleanCentralBundle") {
    description = "Empties build/central-bundle before the modules publish into it."
    delete(centralBundleDir)
}

subprojects {
    plugins.withId("maven-publish") {
        apply(plugin = "signing")
        val publishing = extensions.getByType<PublishingExtension>()
        publishing.repositories {
            maven {
                name = "GitHubPackages"
                url = uri("https://maven.pkg.github.com/$githubRepo")
                credentials {
                    username = providers.gradleProperty("gpr.user")
                        .orElse(providers.environmentVariable("GITHUB_ACTOR")).orNull
                    password = providers.gradleProperty("gpr.key")
                        .orElse(providers.environmentVariable("GITHUB_TOKEN")).orNull
                }
            }
            maven {
                name = "CentralBundle"
                url = uri(centralBundleDir)
            }
        }
        publishing.publications.withType<MavenPublication>().configureEach {
            val publication = this
            // Maven Central wants a javadoc jar beside every jar; the API reference itself is
            // the Dokka HTML (dokkaGenerate), so this one is empty.
            val javadocJar = tasks.register<Jar>("${publication.name}JavadocJar") {
                description = "An empty javadoc jar for the ${publication.name} publication."
                archiveClassifier.set("javadoc")
                archiveAppendix.set(publication.name)
            }
            artifact(javadocJar)
            pom {
                name.set(provider { "CAV Runtime for Kotlin Multiplatform: ${project.name}" })
                description.set(provider { project.description ?: "CAV Runtime SDK: ${project.name}" })
                url.set(repoUrl)
                inceptionYear.set("2026")
                licenses {
                    license {
                        name.set("The Apache License, Version 2.0")
                        url.set("https://www.apache.org/licenses/LICENSE-2.0.txt")
                        distribution.set("repo")
                    }
                    if (project.name == "cav-runtime") {
                        license {
                            name.set("CAV Runtime binaries (proprietary; draft terms)")
                            url.set("$repoUrl/blob/main/LICENSE-BINARIES.md")
                            distribution.set("repo")
                            comments.set("The native libraries inside this artifact are not covered by the Apache License.")
                        }
                    }
                }
                developers {
                    developer {
                        id.set("bitlakelab")
                        name.set("Bit Lake Lab")
                        email.set("admin@bitlakelab.com")
                        organization.set("Bit Lake Lab LLC")
                        organizationUrl.set("https://bitlakelab.com")
                        url.set("https://bitlakelab.com")
                    }
                }
                scm {
                    url.set(repoUrl)
                    connection.set("scm:git:$repoUrl.git")
                    developerConnection.set("scm:git:ssh://git@github.com/$githubRepo.git")
                }
                issueManagement {
                    system.set("GitHub")
                    url.set("$repoUrl/issues")
                }
            }
        }
        extensions.configure<SigningExtension> {
            val key = providers.gradleProperty("signingInMemoryKey").orNull
            when {
                key != null -> {
                    useInMemoryPgpKeys(
                        providers.gradleProperty("signingInMemoryKeyId").orNull,
                        key,
                        providers.gradleProperty("signingInMemoryKeyPassword").orNull,
                    )
                    sign(publishing.publications)
                }
                providers.gradleProperty("cavs.signing.gpg").orNull == "true" -> {
                    useGpgCmd()
                    sign(publishing.publications)
                }
            }
        }
        // Kotlin Multiplatform publications share a module: every publish task waits for every
        // signature (Gradle otherwise reports an undeclared dependency between them).
        tasks.withType<AbstractPublishToMaven>().configureEach { dependsOn(tasks.withType<Sign>()) }
        tasks.matching { it.name.endsWith("ToCentralBundleRepository") }.configureEach {
            dependsOn(cleanCentralBundle)
        }
    }
}

tasks.register<Zip>("centralBundle") {
    description = "Zips every module's signed publication into a Maven Central Portal bundle (no upload)."
    group = "publishing"
    dependsOn(subprojects.map { "${it.path}:publishAllPublicationsToCentralBundleRepository" })
    from(centralBundleDir) { exclude("**/maven-metadata*") }
    archiveFileName.set(provider { "cavs-kmp-$version-central-bundle.zip" })
    destinationDirectory.set(layout.buildDirectory.dir("distributions"))
    doFirst {
        val dir = centralBundleDir.get().asFile
        val unsigned = dir.walkTopDown()
            .filter { it.isFile && it.extension in setOf("jar", "pom", "module", "aar", "klib") }
            .filter { !File(it.path + ".asc").isFile }
            .toList()
        check(unsigned.isEmpty()) {
            "Maven Central needs a signature for every file; unsigned: ${unsigned.take(3).map { it.name }}. " +
                "Pass a key (docs/PUBLISHING.md)."
        }
    }
}
