package archmap.model

import kotlinx.serialization.Serializable

const val GRADLE_MODEL_SCHEMA_VERSION: String = "1.0.0"

@Serializable
data class GradleModelDescriptor(
    val schemaVersion: String = GRADLE_MODEL_SCHEMA_VERSION,
    val projectDir: String,
    val modules: List<GradleModuleDescriptor> = emptyList(),
)

@Serializable
data class GradleModuleDescriptor(
    val gradlePath: String,
    val kind: GradleModuleKind,
    val variant: String? = null,
    val sourceRoots: List<String> = emptyList(),
    val classpath: List<String> = emptyList(),
    val jdkHome: String? = null,
    val languageVersion: String? = null,
    val apiVersion: String? = null,
    val jvmTarget: String? = null,
)

@Serializable
enum class GradleModuleKind {
    @kotlinx.serialization.SerialName("android")
    ANDROID,
    @kotlinx.serialization.SerialName("jvm")
    JVM,
}
