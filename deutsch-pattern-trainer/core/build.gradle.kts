plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}
java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
dependencies {
    api(libs.serialization.json)
    api(libs.coroutines.core)
    testImplementation(libs.junit)
    testImplementation(kotlin("test"))
}
tasks.test {
    // the real course JSON is used as a fixture
    systemProperty("courseJson", rootProject.file("app/src/main/assets/content/german_course.content.json").absolutePath)
    systemProperty("patternBankJson", rootProject.file("app/src/main/assets/content/pattern_bank.json").absolutePath)
    inputs.dir(rootProject.file("app/src/main/assets/sprechkurs"))
    systemProperty("sprechkursDir", rootProject.file("app/src/main/assets/sprechkurs").absolutePath)
    systemProperty("osdJson", rootProject.file("app/src/main/assets/content/osd_mock.json").absolutePath)
}
