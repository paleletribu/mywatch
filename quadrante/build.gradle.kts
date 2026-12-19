plugins { id("com.android.application") }

// Quadrante WatchP 1: solo risorse (Watch Face Format), nessun codice.
android {
    namespace = "it.paleletribu.mywatch.quadrante1"
    compileSdk = 36
    defaultConfig {
        applicationId = "it.paleletribu.mywatch.quadrante1"
        minSdk = 33
        targetSdk = 35
        versionCode = 1
        versionName = "1"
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
    lint { abortOnError = false; checkReleaseBuilds = false }
}
