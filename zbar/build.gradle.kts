import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.vanniktech.maven.publish)
    id("signing")
}

group = "io.github.chrmargra.qrbarcodescanner"
version = "4.0.0"

android {
    namespace = "me.dm7.barcodescanner.zbar"
    compileSdk {
        version = release(version = 37)
    }

    defaultConfig {
        minSdk = 26
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
}

mavenPublishing {
    publishToMavenCentral(automaticRelease = false)
    signAllPublications()

    pom {
        name.set("QR Barcode Scanner - ${project.name}")
        description.set(
            "Android QR code and barcode scanning library. " +
                    "Maintained fork of dm77/barcodescanner."
        )
        url.set("https://github.com/chrmargra/qr-barcode-scanner-android")

        licenses {
            license {
                name.set("Apache License, Version 2.0")
                url.set("https://www.apache.org/licenses/LICENSE-2.0.txt")
                distribution.set("repo")
            }
        }

        developers {
            developer {
                id.set("chrmargra")
                name.set("chrmargra")
                url.set("https://github.com/chrmargra")
            }
        }

        scm {
            url.set("https://github.com/chrmargra/qr-barcode-scanner-android")
            connection.set(
                "scm:git:https://github.com/chrmargra/qr-barcode-scanner-android.git"
            )
            developerConnection.set(
                "scm:git:ssh://git@github.com/chrmargra/qr-barcode-scanner-android.git"
            )
        }
    }
}

signing {
    useGpgCmd()
}

kotlin {
    jvmToolchain(jdkVersion = 21)

    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_21)
    }
}

dependencies {
    api(project(":core"))
    api(fileTree(mapOf("dir" to "libs", "include" to listOf("*.jar"))))
}
