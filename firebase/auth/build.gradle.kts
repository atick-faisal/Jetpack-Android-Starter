/*
 * Copyright 2025 Atick Faisal
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

plugins {
    alias(libs.plugins.jetpack.library)
    alias(libs.plugins.jetpack.dagger.hilt)
    alias(libs.plugins.jetpack.dokka)
    alias(libs.plugins.secrets)
}

android {
    buildFeatures {
        buildConfig = true
    }
    defaultConfig {
        consumerProguardFiles("consumer-rules.pro")
    }
    namespace = "dev.atick.firebase.auth"
}

secrets {
    defaultPropertiesFileName = "secrets.defaults.properties"
    // The plugin copies every key in local.properties into BuildConfig. Ignore all but the one this
    // module reads; to add a key, extend the pattern: "^(?!(GOOGLE_WEB_CLIENT_ID|OTHER_KEY)$)".
    //
    // Assign a new list. The plugin's default list is one object shared by every module, so
    // ignoreList.add() here would also filter the keys of the other modules.
    // https://github.com/google/secrets-gradle-plugin/blob/99169bbd5a734146b5648394098c0b70103cca83/secrets-gradle-plugin/src/main/java/com/google/android/libraries/mapsplatform/secrets_gradle_plugin/SecretsPluginExtension.kt#L29-L38
    ignoreList = mutableListOf("^(?!GOOGLE_WEB_CLIENT_ID$)")
}

dependencies {
    // ... Modules
    implementation(projects.core.android)

    // ... Firebase Auth
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.play.services.auth)

    // ... Credential Manager
    implementation(libs.androidx.credentials)
    implementation(libs.credentials.play.services.auth)
    implementation(libs.identity.google.id)
}