plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val supabaseUrl = System.getenv("SUPABASE_URL") ?: ""
val supabaseKey = System.getenv("SUPABASE_ANON_KEY") ?: ""

android {
    namespace = "com.grandmacontrol.admin"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.grandmacontrol.admin"
        minSdk = 26
        targetSdk = 35
        versionCode = 3
        versionName = "1.2"
        buildConfigField("String", "SUPABASE_URL", "\"$supabaseUrl\"")
        buildConfigField("String", "SUPABASE_ANON_KEY", "\"$supabaseKey\"")
    }

    buildFeatures {
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}
