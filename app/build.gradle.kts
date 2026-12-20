plugins { id("com.android.application") }

val repo = providers.gradleProperty("repo").orElse("OWNER/REPO").get()
val engineTag = providers.gradleProperty("engineTag").orElse("engine-0").get()
val engineSha = providers.gradleProperty("engineSha").orElse("").get()
val hasKs = file("../ks.jks").exists()

android {
    namespace = "com.fm.pro"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.fm.pro"
        minSdk = 30
        targetSdk = 35
        versionCode = (providers.gradleProperty("run").orElse("1").get()).toInt()
        versionName = "1.0.$versionCode"
        buildConfigField("String", "ENGINE_TAG", "\"$engineTag\"")
        buildConfigField("String", "ENGINE_SHA", "\"$engineSha\"")
        buildConfigField("String", "ENGINE_URL", "\"https://github.com/$repo/releases/download/$engineTag/engine-arm64.apk\"")
    }
    signingConfigs {
        if (hasKs) create("rel") {
            storeFile = file("../ks.jks")
            storePassword = System.getenv("KS_PASS")
            keyAlias = System.getenv("KS_ALIAS")
            keyPassword = System.getenv("KS_PASS")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (hasKs) signingConfigs["rel"] else signingConfigs["debug"]
        }
    }
    buildFeatures { buildConfig = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}
dependencies { implementation(project(":shared")) }
