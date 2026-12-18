plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }

android {
    namespace = "it.paleletribu.mywatch.orologio"
    compileSdk = 36
    defaultConfig {
        // Stesso nome dell'app del telefono: serve perché i due si parlino
        applicationId = "it.paleletribu.mywatch"
        minSdk = 30
        targetSdk = 35
        versionCode = 27
        versionName = "Mk 27"
    }
    signingConfigs {
        create("mia") {
            storeFile = rootProject.file("chiave.jks")
            storePassword = "mywatch"
            keyAlias = "mywatch"
            keyPassword = "mywatch"
        }
    }
    buildTypes { getByName("release") { signingConfig = signingConfigs.getByName("mia") } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("com.google.android.gms:play-services-wearable:18.2.0")
}
