plugins {
    alias(libs.plugins.kotlin.jvm)
}
kotlin {
    jvmToolchain(21)
}
dependencies {
    implementation(project(":engine-core"))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}
tasks.test {
    useJUnitPlatform()
}
