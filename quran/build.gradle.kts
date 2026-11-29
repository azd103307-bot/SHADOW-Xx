plugins { id("com.android.application") }
android {
 namespace = "com.islamsobhi.quran"
 compileSdk = 35
 defaultConfig {
  applicationId = "com.quran.offline"
  minSdk = 23
  targetSdk = 35
  versionCode = 3
  versionName = "3.0.0"
 }
 flavorDimensions += "reciter"
 productFlavors {
  create("ajmi") {
   dimension = "reciter"
   applicationIdSuffix = ".ajmi"
   resValue("string", "app_name", "القرآن الكريم - أحمد العجمي")
   buildConfigField("int", "RECITER_INDEX", "1")
  }
  create("islamsobhi") {
   dimension = "reciter"
   applicationIdSuffix = ".islamsobhi"
   resValue("string", "app_name", "القرآن الكريم - إسلام صبحي")
   buildConfigField("int", "RECITER_INDEX", "2")
  }
 }
 buildFeatures { buildConfig = true }
}
