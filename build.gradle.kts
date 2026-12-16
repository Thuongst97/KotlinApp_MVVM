// File build gốc: chỉ khai báo plugin và phiên bản, "apply false" = chưa dùng ở đây.
// Module :app mới thật sự áp dụng plugin.
plugins {
    alias(libs.plugins.android.application) apply false
    // AGP 9 đã tích hợp sẵn Kotlin; dòng này chỉ để chốt phiên bản Kotlin Gradle Plugin
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
}
