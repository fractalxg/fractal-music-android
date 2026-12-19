plugins {
    id("com.android.application") version "8.7.3"
    id("org.jetbrains.kotlin.android") version "2.0.21"
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21"
    id("org.jetbrains.kotlin.kapt") version "2.0.21"
}
android {
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    namespace = "io.github.fractalxg.music"
    compileSdk = 35
    buildToolsVersion = "35.0.0"
    defaultConfig {
        applicationId = "io.github.fractalxg.music"
        minSdk = 26
        targetSdk = 35
        versionName = providers.gradleProperty("releaseName").orElse("0.1.3").get()
        versionCode = providers.gradleProperty("releaseCode").orElse("1").get().toInt()
    }
    buildTypes { getByName("debug") { applicationIdSuffix = ".debug" } }
    buildFeatures { compose = true; buildConfig = true }
}
dependencies {
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.material3:material3:1.3.1")
    implementation("androidx.room:room-ktx:2.6.1")
    kapt("androidx.room:room-compiler:2.6.1")
    implementation("com.google.code.gson:gson:2.11.0")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("junit:junit:4.13.2")
}
tasks.withType<Test>().configureEach {
    systemProperty("robolectric.dependency.repo.url", "https://repo.maven.apache.org/maven2")
    listOf("https.proxyHost","https.proxyPort","robolectric.dependency.dir").forEach { key ->
        System.getProperty(key)?.let { systemProperty(key, it) }
    }
}
