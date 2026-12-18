plugins {
    id("com.android.application")
}

android {
    namespace = "com.shadowx.chat58"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.shadowx.chat58"
        minSdk = 24
        targetSdk = 35
        versionCode = 31
        versionName = "31"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
