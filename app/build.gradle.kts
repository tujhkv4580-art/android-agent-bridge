import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Optional build-time defaults (never committed): -PbridgeProps=/path/to/build.properties
// with keys commandsUrl, webhookUrl, secret, allowedPackages. Values saved in the
// app's settings screen still override these.
val bridgeProps = Properties().apply {
    (findProperty("bridgeProps") as String?)?.let { path ->
        val f = file(path)
        if (f.exists()) f.inputStream().use { load(it) }
    }
}
fun bridgeProp(key: String): String {
    val v = bridgeProps.getProperty(key) ?: ""
    require(v.none { it == '"' || it == '\\' || it == '\n' }) { "bad character in bridge property " + key }
    return "\"" + v + "\""
}

android {
    namespace = "dev.agentbridge"
    compileSdk = 34

    defaultConfig {
        applicationId = "dev.agentbridge"
        minSdk = 26
        targetSdk = 34
        versionCode = 3
        versionName = "0.2.0-nosms"
        buildConfigField("String", "DEFAULT_COMMANDS_URL", bridgeProp("commandsUrl"))
        buildConfigField("String", "DEFAULT_WEBHOOK_URL", bridgeProp("webhookUrl"))
        buildConfigField("String", "DEFAULT_SECRET", bridgeProp("secret"))
        buildConfigField("String", "DEFAULT_ALLOWED_PACKAGES", bridgeProp("allowedPackages"))
    }

    buildTypes {
        release { isMinifyEnabled = false }
    }
    buildFeatures { buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

// No third-party dependencies on purpose: everything uses the Android SDK only,
// so the whole app can be audited in one sitting.
