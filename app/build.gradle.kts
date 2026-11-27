import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.ktlint)
}

android {
    namespace = "dev.aqsar.toddlerlock"
    compileSdk = 36

    defaultConfig {
        applicationId = "dev.aqsar.toddlerlock"
        minSdk = 33
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // One key signs debug and release, so either build updates the other in place.
    // A reinstall would repeat the restricted-settings setup on the tablet.
    System.getenv("TODDLER_LOCK_SIGNING_DIR")?.let { dir ->
        val props = Properties().apply { file("$dir/keystore.properties").inputStream().use { load(it) } }
        val key =
            signingConfigs.create("project") {
                storeFile = file("$dir/${props.getProperty("storeFile")}")
                storePassword = props.getProperty("storePassword")
                keyAlias = props.getProperty("keyAlias")
                keyPassword = props.getProperty("keyPassword")
            }
        buildTypes.configureEach { signingConfig = key }
    }
}

ktlint {
    version = libs.versions.ktlint
}

dependencies {
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.uiautomator)
}
