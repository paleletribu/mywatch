plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }

android {
    namespace = "it.paleletribu.mywatch"
    compileSdk = 36
    defaultConfig {
        applicationId = "it.paleletribu.mywatch"
        minSdk = 28
        targetSdk = 35
        versionCode = 15
        versionName = "Mk 15"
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
    implementation("androidx.activity:activity-ktx:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.webkit:webkit:1.12.1")
    implementation("androidx.health.connect:connect-client:1.1.0")
}

// Icona foto: decodifica app/icona.b64 nella risorsa mipmap prima della build
val generaIcona = tasks.register("generaIcona") {
    doLast {
        val dest = project.file("src/main/res/mipmap-xxxhdpi/icona_foto.png")
        dest.parentFile.mkdirs()
        dest.writeBytes(java.util.Base64.getMimeDecoder().decode(project.file("icona.b64").readText()))
    }
}
tasks.named("preBuild") { dependsOn(generaIcona) }
