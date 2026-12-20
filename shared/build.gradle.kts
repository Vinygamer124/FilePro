plugins { id("com.android.library") }
android {
    namespace = "com.fm.shared"
    compileSdk = 35
    defaultConfig { minSdk = 30 }
    buildFeatures { aidl = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}
dependencies {
    api("dev.rikka.shizuku:api:13.1.5")
    api("dev.rikka.shizuku:provider:13.1.5")
}
