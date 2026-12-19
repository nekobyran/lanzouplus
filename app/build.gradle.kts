plugins { id("com.android.application") }

tasks.withType<JavaCompile>().configureEach { options.compilerArgs.add("-g:none") }

android {
 namespace = "cc.nkbr.lanzouplus"
 compileSdk = 36
 buildFeatures { buildConfig = true; aidl = true }
 androidResources { additionalParameters += listOf("--no-xml-namespaces", "--no-compile-sdk-metadata") }
 packaging.resources.excludes += setOf("org/apache/commons/codec/language/bm/**", "org/apache/commons/codec/language/dmrules.txt")
 defaultConfig { applicationId = "cc.nkbr.lanzouplus"; minSdk = 24; targetSdk = 36; versionCode = 2002005; versionName = "2.2.5" }
 flavorDimensions += "catalog"
 productFlavors {
  create("empty") {
   dimension = "catalog"
   isDefault = true
   applicationId = "cc.nkbr.lanzouplus"
   buildConfigField("boolean", "IS_FULL", "false")
   buildConfigField("String", "OFFICIAL_URL", "\"https://lanzouplus.nkbr.cc/\"")
   resValue("string", "app_name", "LanzouPlus")
  }
 }
 buildTypes {
  getByName("release") { isMinifyEnabled = true; isShrinkResources = true; proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro") }
 }
}

dependencies {
 implementation(files("libs/commons-compress-1.21-android.jar"))
 implementation("net.lingala.zip4j:zip4j:2.11.5")
 implementation("org.tukaani:xz:1.10")
 implementation("org.commonmark:commonmark:0.21.0")
 implementation("org.commonmark:commonmark-ext-gfm-tables:0.21.0")
 implementation("org.commonmark:commonmark-ext-gfm-strikethrough:0.21.0")
 implementation("org.commonmark:commonmark-ext-task-list-items:0.21.0")
 implementation("org.commonmark:commonmark-ext-heading-anchor:0.21.0")
 implementation("dev.rikka.shizuku:api:13.1.5")
 implementation("dev.rikka.shizuku:provider:13.1.5")
 compileOnly("androidx.annotation:annotation:1.3.0")
}
