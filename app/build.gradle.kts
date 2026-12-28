// SPDX-FileCopyrightText: 2026 Emellane
// SPDX-License-Identifier: GPL-3.0-or-later

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

android {
    namespace = "com.droidserver.pro"
    // Android 15 (API 35) est la cible stable actuelle.
    // Remplacer par 37 si le SDK Android 17 Preview/Final est installé dans Android Studio.
    compileSdk = 35

    defaultConfig {
        applicationId = "com.droidserver.pro"
        minSdk = 34 // Android 14 minimum requis
        targetSdk = 35
        versionCode = 11
        versionName = "1.0.10"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorCredentialsSupport(this)
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // Pour signer la release, configurer signingConfigs ou utiliser apksigner / Android Studio.
        }
        debug {
            isMinifyEnabled = false
            applicationIdSuffix = ""
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += setOf(
                "META-INF/DEPENDENCIES",
                "META-INF/LICENSE",
                "META-INF/LICENSE.txt",
                "META-INF/license.txt",
                "META-INF/LICENSE.md",
                "META-INF/NOTICE",
                "META-INF/NOTICE.txt",
                "META-INF/notice.txt",
                "META-INF/NOTICE.md",
                "META-INF/ASL2.0",
                "META-INF/INDEX.LIST",
                "META-INF/io.netty.versions.properties",
                "META-INF/versions/9/OSGI-INF/MANIFEST.MF",
                "META-INF/*.kotlin_module",
                // Tables de paramètres Picnic (BouncyCastle PQC) inutilisées :
                // Nocturne n'active que Ed25519/RSA/ECDSA côté SSH et TLS.
                "org/bouncycastle/pqc/crypto/picnic/*.bin.properties"
            )
            pickFirsts += setOf(
                "META-INF/services/java.nio.file.spi.FileSystemProvider",
                "org/apache/sshd/sshd-version.properties"
            )
        }
    }
}

private fun vectorCredentialsSupport(config: com.android.build.api.dsl.ApplicationDefaultConfig) {
    config.vectorDrawables.useSupportLibrary = true
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.navigation.compose)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)

    implementation(libs.androidx.documentfile)
    implementation(libs.androidx.security.crypto)
    implementation(libs.kotlinx.coroutines.android)

    // Moteur SFTP / SSH réel
    implementation(libs.sshd.core) {
        exclude(group = "org.apache.sshd", module = "sshd-osgi")
    }
    implementation(libs.sshd.sftp) {
        exclude(group = "org.apache.sshd", module = "sshd-osgi")
    }

    // Moteur FTPS / FTP réel
    implementation(libs.ftpserver.core) {
        exclude(group = "org.slf4j", module = "slf4j-reload4j")
        exclude(group = "log4j", module = "log4j")
    }

    // Cryptographie BouncyCastle + EdDSA natif (certificats X.509, clés Ed25519/RSA)
    implementation(libs.bcprov.jdk18on)
    implementation(libs.bcpkix.jdk18on)
    implementation(libs.eddsa)

    // Journalisation SLF4J
    implementation(libs.slf4j.api)
    implementation(libs.slf4j.simple)

    // Génération QR Code de connexion rapide
    implementation(libs.zxing.core)

    // Tests unitaires et intégration JVM
    testImplementation(libs.junit)
    testImplementation(libs.mockk)
    testImplementation(libs.turbine)
    testImplementation(libs.kotlinx.coroutines.test)

    // Tests instrumentés Android
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)

    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)
}
