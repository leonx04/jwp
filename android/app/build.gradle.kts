plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.jwp.app"
    // Các thư viện AndroidX mới yêu cầu biên dịch với SDK 37.1 trở lên (targetSdk vẫn là 36).
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "com.jwp.app"
        // 33: hiệu ứng kính khúc xạ dùng AGSL (RuntimeShader); LocaleManager đổi ngôn ngữ từng app.
        minSdk = 33
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"

        // Chỉ đóng gói đúng các ABI mà lõi Rust được biên dịch.
        ndk {
            abiFilters += listOf("arm64-v8a", "x86_64")
        }
    }

    buildTypes {
        release {
            // TẠM: ký bằng khoá debug để cài thử bản release lên máy. Phải thay bằng khoá phát hành thật
            // trước khi đưa app cho người khác.
            signingConfig = signingConfigs.getByName("debug")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.kotlinx.coroutines.android)

    // Kính trong suốt kiểu liquid glass
    implementation(libs.kyant.backdrop)
    implementation(libs.kyant.shapes)

    // Nhận dạng chữ trên biên lai: mô hình Latin đóng gói sẵn, chạy hoàn toàn trên máy
    implementation(libs.mlkit.text.recognition)

    // UniFFI (mã Kotlin tự sinh) gọi lõi Rust qua JNA
    implementation("${libs.jna.get()}@aar")

    debugImplementation(libs.androidx.compose.ui.tooling)
    implementation(libs.androidx.compose.ui.tooling.preview)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
