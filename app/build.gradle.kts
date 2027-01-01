plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.nlhaiuy.nlive"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }
    defaultConfig {
        applicationId = "com.nlhaiuy.nlive"
        minSdk = 26
        targetSdk = 35
        // 每次打包递增，用于判断是否有新版本
        versionCode = 100 + (System.getenv("GITHUB_RUN_NUMBER")?.toInt() ?: 0)
        versionName = "1.13"
    }
    buildFeatures {
        compose = true
        aidl = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.material3:material3:1.6.0-alpha03")
    implementation("androidx.compose.material:material-icons-core")
    implementation("io.coil-kt.coil3:coil-compose:3.7.0")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.7.0")
    implementation("androidx.activity:activity-compose:1.14.0-alpha03")
    implementation("androidx.media3:media3-exoplayer:1.12.0-rc02")
    implementation("androidx.media3:media3-exoplayer-hls:1.12.0-rc02")
    implementation("androidx.media3:media3-ui:1.12.0-rc02")
    implementation("androidx.media3:media3-session:1.12.0-rc02")
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
    implementation("com.squareup.okhttp3:okhttp:5.5.1")
    implementation("com.google.zxing:core:3.6.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.12.0-rc01")
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation(platform("androidx.compose:compose-bom:2026.12.00"))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation(platform("androidx.compose:compose-bom:2026.12.00"))
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    testImplementation("org.robolectric:robolectric:4.16.1")
    testImplementation("com.vaadin.external.google:android-json:0.0.20131108.vaadin1")
}

tasks.withType<Test> {
    // 新版电脑 Java 禁用了 TLS_RSA 套件，安卓仍支持，这里恢复以免误报
    val security = file("probe.security")
    if (security.exists()) systemProperty("java.security.properties", security.absolutePath)
    systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2")
    testLogging { showStandardStreams = true }
}

android {
    testOptions { unitTests.isIncludeAndroidResources = true }
}
