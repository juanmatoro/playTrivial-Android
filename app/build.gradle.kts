plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.serialization)
    // Lee app/google-services.json (configuración del proyecto de Firebase)
    alias(libs.plugins.google.services)
}

android {
    namespace = "com.juanmatoro.playtrivial"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.juanmatoro.playtrivial"
        minSdk = 30
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            optimization {
                enable = false
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    // ViewBinding genera una clase por cada layout XML con referencias tipadas a
    // sus vistas: el equivalente a los @IBOutlet de iOS, pero generado solo.
    buildFeatures {
        viewBinding = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.recyclerview)
    // lifecycleScope: corrutinas ligadas al ciclo de vida de la Activity (para el reloj de la partida)
    implementation(libs.androidx.lifecycle.runtime.ktx)

    // kotlinx.serialization y corrutinas: mensajes JSON y red de la partida online
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    // Firebase: partidas por internet (usuario anónimo + Realtime Database)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.database)

    // Gson: convierte los modelos a JSON y viceversa (el equivalente a Codable en iOS).
    implementation(libs.gson)

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
}
