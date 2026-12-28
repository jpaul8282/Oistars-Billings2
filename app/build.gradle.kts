import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy
import java.awt.AWTEvent
import java.awt.EventQueue
import java.awt.Toolkit
import java.io.File
import javax.swing.SwingUtilities

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.roborazzi)
  alias(libs.plugins.secrets)
  alias(libs.plugins.google.services)
}

android {
  namespace = "com.oistars.billings"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "com.oistars.billings"
    minSdk = 24
    targetSdk = 36
    versionCode = 13
    versionName = "13.0"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  signingConfigs {
    val keystorePath = System.getenv("KEYSTORE_PATH")
    val keystorePassword = System.getenv("STORE_PASSWORD")
    val keyAliasValue = System.getenv("KEY_ALIAS") ?: "upload"
    val keyPasswordValue = System.getenv("KEY_PASSWORD")

    if (keystorePath != null && keystorePassword != null && keyPasswordValue != null) {
      create("release") {
        val keystoreFile = file(keystorePath)
        if (keystoreFile.exists()) {
          storeFile = keystoreFile
          storePassword = keystorePassword
          keyAlias = keyAliasValue
          keyPassword = keyPasswordValue
        }
      }
    }

    create("debugConfig") {
      storeFile = file("${rootDir}/debug.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }

  buildTypes {
    release {
      isCrunchPngs = false
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      signingConfigs.findByName("release")?.let { signingConfig = it }
    }
    debug { signingConfig = signingConfigs.getByName("debugConfig") }
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }

  buildFeatures {
    compose = true
    buildConfig = true
  }

  testOptions { unitTests { isIncludeAndroidResources = true } }

  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }

  lint {
    checkReleaseBuilds = false
    abortOnError = false
  }
}

secrets {
  propertiesFileName = ".env"
  defaultPropertiesFileName = ".env.example"
  ignoreList.addAll(
    listOf(
      "FIREBASE_APPCHECK_DEBUG_TOKEN",
      "STRIPE_SECRET_KEY",
      "STRIPE_CONNECT_ACCOUNT_ID",
      "STRIPE_WEBHOOK_SECRET",
      "WERO_WEBHOOK_SECRET",
      "ING_CLIENT_ID",
      "ING_CLIENT_SECRET",
      "ING_SIGNING_KEY_PEM",
      "ING_TLS_CERT_PEM",
      "ING_TLS_KEY_PEM",
      "GEMINI_API_KEY"
    )
  )
}

googleServices { missingGoogleServicesStrategy = MissingGoogleServicesStrategy.ERROR }

dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(platform(libs.firebase.bom))
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.runtime)
  // implementation(libs.converter.moshi)
  // implementation(libs.firebase.ai)
  // implementation(libs.firebase.appcheck.recaptcha)
  implementation(libs.firebase.firestore)
  implementation(libs.firebase.auth)
  // implementation(libs.androidx.credentials)
  // implementation(libs.androidx.credentials.play.services)
  // implementation(libs.googleid)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  // implementation(libs.logging.interceptor)
  // implementation(libs.moshi.kotlin)
  implementation(libs.okhttp)
  implementation(libs.androidx.biometric)
  implementation(libs.zxing.core)
  implementation(libs.stripe.android)
  implementation(libs.androidx.work.runtime.ktx)
  // implementation(libs.retrofit)

  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  testImplementation(libs.roborazzi)
  testImplementation(libs.roborazzi.compose)
  testImplementation(libs.roborazzi.junit.rule)

  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)

  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)

  "ksp"(libs.androidx.room.compiler)
  // "ksp"(libs.moshi.kotlin.codegen)
}

// Guard against KSP2 (symbol-processing-aa-embeddable) BinaryFileTypeDecompilers posting
// SwingUtilities.invokeLater callbacks onto AWT-EventQueue-0 that race with KSP's
// Disposer clearing ApplicationManager.getApplication().
tasks.withType<com.google.devtools.ksp.gradle.KspAATask>().configureEach {
  doFirst {
    System.setProperty("java.awt.headless", "true")
    synchronized(System.getProperties()) {
      if (System.getProperty("oistars.ksp.awtQueueGuarded") == null) {
        System.setProperty("oistars.ksp.awtQueueGuarded", "true")
        try {
          val queue = Toolkit.getDefaultToolkit().systemEventQueue
          queue.push(object : EventQueue() {
            override fun dispatchEvent(event: AWTEvent) {
              try {
                super.dispatchEvent(event)
              } catch (e: NullPointerException) {
                val msg = e.message ?: ""
                val fromKspDisposedApp =
                  msg.contains("ApplicationManager.getApplication()") &&
                    e.stackTrace.any { it.className.startsWith("ksp.com.intellij.") }
                if (!fromKspDisposedApp) throw e
              }
            }
          })
          SwingUtilities.invokeAndWait {}
        } catch (_: Throwable) {
          // Ignore if toolkit/queue cannot be initialized in restricted environments
        }
      }
    }
  }
}

val verifyReleaseSigning by tasks.registering {
  val envKeystorePath = providers.environmentVariable("KEYSTORE_PATH")
  val envStorePassword = providers.environmentVariable("STORE_PASSWORD")
  val envKeyPassword = providers.environmentVariable("KEY_PASSWORD")
  doLast {
    val keystorePath = envKeystorePath.orNull
    val storePassword = envStorePassword.orNull
    val keyPassword = envKeyPassword.orNull
    if (keystorePath.isNullOrBlank() || storePassword.isNullOrBlank() || keyPassword.isNullOrBlank()) {
      throw GradleException(
        "Release signing credentials missing. Provide KEYSTORE_PATH, STORE_PASSWORD, and KEY_PASSWORD via GitHub Actions Secrets or CI environment before packaging release builds."
      )
    }
    val keystoreFile = File(keystorePath)
    if (!keystoreFile.exists()) {
      throw GradleException("Release keystore file does not exist at KEYSTORE_PATH: $keystorePath")
    }
  }
}

tasks.configureEach {
  if (name in setOf("packageRelease", "packageReleaseBundle", "assembleRelease", "bundleRelease", "signReleaseBundle", "signReleaseApk")) {
    dependsOn(verifyReleaseSigning)
  }
}

