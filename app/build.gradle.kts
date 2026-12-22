plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// sem a chave de assinatura (testes), usa a de desenvolvimento
val hasKey = file(System.getenv("CINETV_KS_FILE") ?: "cinetv-v2.jks").exists()
val buildNumber = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1

android {
    namespace = "com.fadiga.cinetv"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.fadiga.cinetv.lite"
        minSdk = 24
        targetSdk = 35
        versionCode = buildNumber
        versionName = "lite.$buildNumber"
        // só o pacote do teste automático aceita um servidor vindo de fora
        buildConfigField("boolean", "CI_TEST", "${project.hasProperty("ciTest")}")
        // Nenhuma chave de API é embutida no APK (ele é público): as chaves ficam só no aparelho,
        // criptografadas, e são enviadas pelo celular (QR em Ajustes).
    }

    signingConfigs {
        create("release") {
            // Chave fixa para que as atualizações instalem por cima da versão anterior.
            // chave decifrada no build com o segredo CINETV_SIGN_KEY (a cifrada fica em cinetv-v2.jks.enc)
            storeFile = file(System.getenv("CINETV_KS_FILE") ?: "cinetv-v2.jks")
            storePassword = System.getenv("CINETV_KS_PASS") ?: "cinetv-local"
            keyAlias = "cinetv"
            keyPassword = System.getenv("CINETV_KS_PASS") ?: "cinetv-local"
        }
    }

    buildTypes {
        release {
            // R8: código menor e mais rápido em aparelhos fracos
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName(if (hasKey) "release" else "debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    lint { checkReleaseBuilds = false }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.tv:tv-material:1.0.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")

    val media3 = "1.5.1"
    implementation("androidx.media3:media3-exoplayer:$media3")
    implementation("androidx.media3:media3-exoplayer-hls:$media3")
    implementation("androidx.media3:media3-ui:$media3")
    implementation("androidx.media3:media3-datasource-okhttp:$media3")

    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("com.google.zxing:core:3.5.3")
}
