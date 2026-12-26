plugins {
    alias(libs.plugins.kotlin.jvm)
    application
}
application {
    mainClass.set("dev.sovereign.nodesengine.tools.WadInspectorKt")
}
kotlin {
    jvmToolchain(21)
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}
dependencies {
    implementation(project(":engine-core"))
    implementation(project(":engine-vanilla"))
    implementation(project(":engine-ext"))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}
tasks.test {
    useJUnitPlatform()
}
