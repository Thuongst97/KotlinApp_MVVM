plugins {
    alias(libs.plugins.android.application)
    // Bật Compose compiler: biến hàm @Composable thành code có thể recompose
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.example.climate"
    // Compose 1.13 (BOM 2026.12.00) bắt buộc biên dịch với API 37.1 trở lên.
    // compileSdk chỉ ảnh hưởng lúc biên dịch, không đổi hành vi app trên xe Android 14.
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.example.climate"
        minSdk = 29      // Android 10, AAOS cũ nhất còn phổ biến
        targetSdk = 34   // Android 14, đúng phiên bản AAOS đích
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel)
    implementation(libs.androidx.lifecycle.runtime.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui.tooling.preview)
    // Chỉ cần cho @Preview và Layout Inspector, không đưa vào bản release
    debugImplementation(libs.androidx.compose.ui.tooling)

    // Unit test chạy trên JVM của máy build
    testImplementation(libs.junit)

    // UI test chạy trên thiết bị/emulator
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    // Khai báo Activity rỗng mà createComposeRule() cần
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
