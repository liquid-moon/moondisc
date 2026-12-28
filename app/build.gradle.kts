import java.util.Properties

plugins { id("com.android.application") }

// Releases are signed with your own key. It stays out of git: see docs/RELEASING.md.
val signing = Properties().apply { rootProject.file("keystore.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) } }

android {
    namespace = "io.github.moondisc"
    compileSdk = 37
    defaultConfig {
        applicationId = "io.github.moondisc"
        minSdk = 24
        targetSdk = 34
        versionCode = 19
        versionName = "0.13.10"
    }
    if (signing.containsKey("storeFile")) signingConfigs.create("release") {
        storeFile = rootProject.file(signing.getProperty("storeFile"))
        storePassword = signing.getProperty("storePassword")
        keyAlias = signing.getProperty("keyAlias")
        keyPassword = signing.getProperty("keyPassword")
    }
    buildTypes { release { signingConfig = signingConfigs.findByName("release") } }
    packaging { jniLibs { useLegacyPackaging = true } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_1_8; targetCompatibility = JavaVersion.VERSION_1_8 }
    lint { checkReleaseBuilds = false; abortOnError = false }
}
