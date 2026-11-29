plugins {
    id("com.android.application")
}

android {
    namespace = "com.ahmed.tvweb"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.ahmed.tvweb"
        minSdk = 22          // Fire OS 5 (Fire TV Stick 2nd gen) and newer
        targetSdk = 34
        versionCode = 2
        versionName = "2.0"
    }

    // Fixed signing key kept in the repo, so new versions install over old ones.
    signingConfigs {
        create("release") {
            storeFile = file("translefy.keystore")
            storePassword = "translefy2026"
            keyAlias = "translefy"
            keyPassword = "translefy2026"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
}
