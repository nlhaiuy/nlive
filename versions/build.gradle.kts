repositories {
    google()
    mavenCentral()
    gradlePluginPortal()
}

val modules = listOf(
    "com.android.tools.build:gradle", "org.jetbrains.kotlin:kotlin-gradle-plugin",
    "androidx.compose:compose-bom", "androidx.compose.material3:material3",
    "androidx.compose.material:material-icons-core", "androidx.activity:activity-compose",
    "androidx.media3:media3-exoplayer", "androidx.core:core-ktx", "androidx.lifecycle:lifecycle-runtime-compose",
    "io.coil-kt.coil3:coil-compose", "dev.rikka.shizuku:api", "com.squareup.okhttp3:okhttp",
    "com.google.zxing:core", "org.jetbrains.kotlinx:kotlinx-coroutines-android"
)

fun newest(module: String, stableOnly: Boolean): String {
    val config = configurations.detachedConfiguration(dependencies.create("$module:+@pom"))
    config.isTransitive = false
    if (stableOnly) config.resolutionStrategy.componentSelection.all {
        if (Regex("(?i)(alpha|beta|rc|dev|snapshot|-M\\d|eap)").containsMatchIn(candidate.version)) reject("pre")
    }
    return config.resolvedConfiguration.firstLevelModuleDependencies.single().moduleVersion
}

tasks.register("latest") {
    doLast { modules.forEach { println("LATEST $it stable=${newest(it, true)} any=${newest(it, false)}") } }
}
