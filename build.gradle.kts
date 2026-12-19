// The laptop swaps the JVM placeholder for the Android template. Only that
// build needs AGP on the same classpath as the shared Kotlin plugin.
buildscript {
    val app = file("app-android/build.gradle.kts")
    if (app.readText().contains("id(\"com.android.application\")")) {
        repositories {
            google()
            mavenCentral()
        }
        dependencies {
            classpath("com.android.tools.build:gradle:8.7.3")
        }
    }
}

plugins {
    alias(libs.plugins.kotlin.jvm) apply false
}

// JDK 21 runs the build; Java and Kotlin both emit JVM 17 bytecode.
subprojects {
    pluginManager.withPlugin("org.jetbrains.kotlin.jvm") {
        extensions.configure<JavaPluginExtension> {
            sourceCompatibility = JavaVersion.VERSION_17
            targetCompatibility = JavaVersion.VERSION_17
        }
    }
}
