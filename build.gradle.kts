buildscript {
    // AGP 9 内置 Kotlin 支持，这里指定使用的 Kotlin 版本
    dependencies { classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.5.20-Beta1") }
}

plugins {
    id("com.android.application") version "9.7.0-alpha02" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.20-Beta1" apply false
}
