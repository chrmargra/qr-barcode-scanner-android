import org.gradle.api.publish.maven.MavenPublication
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.library)
    id("maven-publish")
}

group = "me.dm7.barcodescanner"
version = "4.0.0"

android {
    namespace = "me.dm7.barcodescanner.zxing"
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

    publishing {
        singleVariant(variantName = "release") {
            withSourcesJar()
        }
    }
}

publishing {
    publications {
        register<MavenPublication>(name = "release") {
            groupId = project.group.toString()
            artifactId = "zxing"
            version = project.version.toString()

            afterEvaluate {
                from(components["release"])
            }
        }
    }
}

kotlin {
    jvmToolchain(jdkVersion = 21)

    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_21)
    }
}

dependencies {
    api(project(":core"))
    api(libs.zxing.core)
}
