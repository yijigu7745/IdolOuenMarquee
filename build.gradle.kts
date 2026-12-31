// 根构建脚本：使用本机已缓存的 AGP 8.0.1 + Kotlin 1.9.22（Gradle 8.0.1），可离线构建
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.android) apply false
}

tasks.register<Delete>("clean") {
    delete(rootProject.layout.buildDirectory)
}
