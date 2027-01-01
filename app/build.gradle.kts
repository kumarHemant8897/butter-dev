import java.util.Base64
import java.util.Properties

plugins {
    alias(libs.plugins.musicsocial.android.application)
    alias(libs.plugins.musicsocial.android.compose)
    alias(libs.plugins.musicsocial.hilt)
}

/**
 * Backend secrets come from local.properties (developers) or environment variables (CI), never
 * from source control. Read through Gradle providers so the configuration cache notices changes.
 */
val localProperties: Properties = Properties().apply {
    providers.fileContents(rootProject.layout.projectDirectory.file("local.properties"))
        .asText.orNull?.let { load(it.reader()) }
}

fun secret(name: String): String =
    (localProperties.getProperty(name) ?: providers.environmentVariable(name).orNull ?: "").trim()

/** Refuses to build with a Supabase secret/service_role key, which bypasses Row Level Security. */
fun requirePublishableKey(name: String, key: String) {
    val isSecretKey = key.startsWith("sb_secret_")
    val isServiceRoleJwt = key.split('.').getOrNull(1)?.let { payload ->
        runCatching { String(Base64.getUrlDecoder().decode(payload)) }.getOrNull()?.contains("\"service_role\"")
    } == true
    if (isSecretKey || isServiceRoleJwt) {
        throw GradleException("$name is a Supabase secret/service_role key. Use the publishable (anon) key in the app.")
    }
}

fun quoted(value: String): String = "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

android {
    namespace = "com.yourcompany.musicsocial"

    defaultConfig {
        // Permanent: another id is another app, so installed copies would not update. The code
        // package (namespace above) is independent of it.
        applicationId = "io.github.kumarhemant8897.butter"
        versionCode = 7
        versionName = "0.3.4"
    }

    buildFeatures {
        buildConfig = true
    }

    // Optional https address of the hosted web/invite page. Without it invites carry the username only.
    defaultConfig.buildConfigField("String", "INVITE_WEB_URL", quoted(secret("INVITE_WEB_URL")))

    // Optional https address of the hosted web/privacy page. Without it the app shows no privacy link.
    defaultConfig.buildConfigField("String", "PRIVACY_POLICY_URL", quoted(secret("PRIVACY_POLICY_URL")))

    // Off: the app never plays Apple's 30-second previews and opens songs in Apple Music instead.
    val previews = secret("PREVIEWS_ENABLED").ifEmpty { "true" }
    if (previews != "true" && previews != "false") throw GradleException("PREVIEWS_ENABLED must be true or false, not \"$previews\".")
    defaultConfig.buildConfigField("boolean", "PREVIEWS_ENABLED", previews)

    // Full songs from Audius. TESTING ONLY: on in dev builds, off in prod builds unless switched on here.
    val fullSongs = secret("FULL_SONGS_ENABLED")
    if (fullSongs !in setOf("", "true", "false")) throw GradleException("FULL_SONGS_ENABLED must be true or false, not \"$fullSongs\".")

    flavorDimensions += "environment"
    productFlavors {
        create("dev") {
            dimension = "environment"
            applicationIdSuffix = ".dev"
            versionNameSuffix = "-dev"
            buildConfigField("boolean", "FULL_SONGS_ENABLED", fullSongs.ifEmpty { "true" })
            val url = secret("SUPABASE_URL")
            val key = secret("SUPABASE_ANON_KEY")
            requirePublishableKey("SUPABASE_ANON_KEY", key)
            buildConfigField("String", "SUPABASE_URL", quoted(url))
            buildConfigField("String", "SUPABASE_ANON_KEY", quoted(key))
        }
        create("prod") {
            dimension = "environment"
            buildConfigField("boolean", "FULL_SONGS_ENABLED", fullSongs.ifEmpty { "false" })
            val url = secret("PROD_SUPABASE_URL")
            val key = secret("PROD_SUPABASE_ANON_KEY")
            requirePublishableKey("PROD_SUPABASE_ANON_KEY", key)
            buildConfigField("String", "SUPABASE_URL", quoted(url))
            buildConfigField("String", "SUPABASE_ANON_KEY", quoted(key))
        }
    }

    // The keystore and its passwords stay outside the repository (local.properties or CI variables).
    // Without them the release build is simply left unsigned.
    val releaseStoreFile = secret("RELEASE_STORE_FILE")
    val releaseSigning = if (releaseStoreFile.isNotEmpty()) {
        signingConfigs.create("release") {
            storeFile = file(releaseStoreFile)
            storePassword = secret("RELEASE_STORE_PASSWORD")
            keyAlias = secret("RELEASE_KEY_ALIAS")
            keyPassword = secret("RELEASE_KEY_PASSWORD")
        }
    } else {
        null
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = releaseSigning
        }
    }

    packaging {
        resources {
            excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "/META-INF/INDEX.LIST", "/META-INF/io.netty.versions.properties")
        }
    }
}

dependencies {
    implementation(projects.core.common)
    implementation(projects.core.database)
    implementation(projects.core.datastore)
    implementation(projects.core.designsystem)
    implementation(projects.core.domain)
    implementation(projects.core.navigation)
    implementation(projects.core.network)
    implementation(projects.core.playback)
    implementation(projects.core.ui)

    // Data modules are wired here and only here: features see repository interfaces, never these.
    implementation(projects.data.auth)
    implementation(projects.data.chat)
    implementation(projects.data.music)
    implementation(projects.data.user)

    implementation(projects.feature.auth)
    implementation(projects.feature.chat)
    implementation(projects.feature.discover)
    implementation(projects.feature.home)
    implementation(projects.feature.music)
    implementation(projects.feature.player)
    implementation(projects.feature.profile)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.collections.immutable)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.timber)

    testImplementation(projects.core.testing)
    androidTestImplementation(libs.androidx.navigation.testing)
}
