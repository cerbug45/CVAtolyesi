import java.util.Properties

plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android {
  namespace = "com.baris.cvmaker"
  compileSdk = 36
  defaultConfig { applicationId = "com.baris.cvmaker"; minSdk = 24; targetSdk = 36; versionCode = 10; versionName = "1.8"
    // Varsayılan (debug): Google TEST kimlikleri
    manifestPlaceholders["admobAppId"] = "ca-app-pub-3940256099942544~3347511713"
    buildConfigField("String", "AD_BANNER", "\"ca-app-pub-3940256099942544/6300978111\"")
    buildConfigField("String", "AD_INTER", "\"ca-app-pub-3940256099942544/1033173712\"")
    buildConfigField("String", "AD_REWARD", "\"ca-app-pub-3940256099942544/5224354917\"")
  }
  // İmza bilgileri keystore.properties dosyasından okunur (paylaşma, git'e ekleme)
  val ks = rootProject.file("keystore.properties")
  if (ks.exists()) {
    val k = Properties().apply { ks.inputStream().use { load(it) } }
    signingConfigs { create("release") {
      storeFile = rootProject.file(k.getProperty("storeFile")); storePassword = k.getProperty("storePassword")
      keyAlias = k.getProperty("keyAlias"); keyPassword = k.getProperty("keyPassword")
    } }
  }
  buildFeatures { buildConfig = true }
  buildTypes { release { isMinifyEnabled = true; isShrinkResources = true
    signingConfig = signingConfigs.findByName("release")
    // Gerçek AdMob kimlikleri yalnızca release sürümünde
    manifestPlaceholders["admobAppId"] = "ca-app-pub-3173648323374362~6111046846"
    buildConfigField("String", "AD_BANNER", "\"ca-app-pub-3173648323374362/2171801833\"")
    buildConfigField("String", "AD_INTER", "\"ca-app-pub-3173648323374362/5919475153\"")
    buildConfigField("String", "AD_REWARD", "\"ca-app-pub-3173648323374362/1980230148\"")
    proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt")) } }
  compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
  kotlinOptions { jvmTarget = "17" }
}
dependencies {
  implementation("com.android.billingclient:billing:8.3.0")
  implementation("androidx.core:core-ktx:1.15.0")
  implementation("com.google.android.gms:play-services-ads:24.4.0")
  implementation("com.google.android.ump:user-messaging-platform:3.2.0")
}
