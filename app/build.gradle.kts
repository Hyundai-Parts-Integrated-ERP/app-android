plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

/**
 * 앱이 붙을 서버 주소. 빌드할 때 `-Pallright.baseUrl=https://.../`로 바꿀 수 있다(끝은 `/`).
 * 예: debug 앱을 배포 서버에 붙여 확인할 때 `./gradlew installDebug -Pallright.baseUrl=https://api.allright-erp.com/`
 * 주지 않으면 debug는 로컬 서버, release는 배포 서버를 쓴다.
 */
val baseUrlOverride: String? = providers.gradleProperty("allright.baseUrl").orNull?.also {
    require(it.endsWith("/")) { "allright.baseUrl은 /로 끝나야 합니다: $it" }
}

android {
    namespace = "com.allright.app"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.allright.app"
        minSdk = 31
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug {
            // 로컬 서버(Gateway). 기기를 연결하고 `adb reverse tcp:8080 tcp:8080`을 실행하면 기기의 localhost:8080이
            // 이 컴퓨터의 8080으로 이어진다. 에뮬레이터와 USB로 연결한 폰 모두 같다.
            buildConfigField("String", "BASE_URL", "\"${baseUrlOverride ?: "http://localhost:8080/"}\"")
        }
        release {
            // 배포 서버(Gateway, HTTPS). release는 HTTPS만 허용한다(res/xml/network_security_config.xml).
            buildConfigField("String", "BASE_URL", "\"${baseUrlOverride ?: "https://api.allright-erp.com/"}\"")
            // 발표·시연용으로 debug 키로 서명한다. 스토어에 올릴 때는 저장소 밖 키스토어로 바꾼다.
            signingConfig = signingConfigs.getByName("debug")
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)
    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.kotlinx.serialization)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging.interceptor)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.compose)
    implementation(libs.androidx.camera.mlkit.vision)
    implementation(libs.play.services.mlkit.barcode.scanning)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
