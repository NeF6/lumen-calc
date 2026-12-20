plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.compiler)
}

android {
  namespace = "com.lumen.calc"
  compileSdk = 36
  defaultConfig {
    applicationId = "com.lumen.calc"
    minSdk = 24
    targetSdk = 36
    versionCode = 23
    versionName = "2.3.078"
  }

  buildTypes {
    release {
      // For open-source convenience: sign releases with the builder's debug key.
      // Replace with your own release keystore before publishing to a store.
      signingConfig = signingConfigs.getByName("debug")
      isMinifyEnabled = false
      isShrinkResources = false
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
    }
  }
  flavorDimensions += "edition"
  productFlavors {
    create("standard") {
      dimension = "edition"
    }
    create("ai") {
      dimension = "edition"
      applicationIdSuffix = ".ai"
      versionCode = 10600
      versionName = "10.6.0"
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
  buildFeatures {
    compose = true
  }
  packaging {
    resources {
      excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
  }
}

kotlin {
  jvmToolchain(17)
}

dependencies {
  val composeBom = platform(libs.androidx.compose.bom)
  implementation(composeBom)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.compose.material3)
  implementation("com.google.mlkit:text-recognition:16.0.1")
  debugImplementation(libs.androidx.compose.ui.tooling)
  testImplementation("junit:junit:4.13.2")
  testImplementation("org.json:json:20240303")
}
