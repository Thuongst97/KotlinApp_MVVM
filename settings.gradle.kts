// Nơi Gradle tìm plugin (AGP, Kotlin Compose compiler)
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

// Nơi Gradle tìm thư viện; cấm module tự khai báo repository riêng để mọi thứ ở một chỗ
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "ClimateDemo"
include(":app")
