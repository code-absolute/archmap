package archmap.analyzer

import archmap.model.Confidence
import archmap.model.GradleModelDescriptor
import archmap.model.GradleModuleDescriptor
import archmap.model.GradleModuleKind
import archmap.model.PatternKind
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class PatternDetectionTest {
    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `detects repository port and implementation with evidence`() {
        val diagram = analyze(
            """
            package com.example

            interface UserRepository {
                fun get(id: String): String
            }

            class UserRepositoryImpl : UserRepository {
                override fun get(id: String): String = id
            }
            """.trimIndent(),
        )

        val group = diagram.patterns.single { it.pattern == PatternKind.REPOSITORY }
        assertThat(group.confidence).isEqualTo(Confidence.HIGH)
        assertThat(group.participants).containsExactlyInAnyOrder(
            "com.example.UserRepository",
            "com.example.UserRepositoryImpl",
        )
        assertThat(group.evidence.map { it.kind.name }).contains("SUPERTYPE")
        assertThat(diagram.types.first { it.id == "com.example.UserRepository" }.roles).contains("repository")
        assertThat(diagram.types.first { it.id == "com.example.UserRepositoryImpl" }.roles).contains("repository-impl")
    }

    @Test
    fun `detects use-case role with single public invoke callable`() {
        val diagram = analyze(
            """
            package com.example

            interface UserRepository

            class GetUserUseCase(private val repository: UserRepository) {
                suspend operator fun invoke(id: String): String = load(id)
                private fun load(id: String): String = id
            }
            """.trimIndent(),
        )

        val useCase = diagram.types.first { it.id == "com.example.GetUserUseCase" }
        assertThat(useCase.roles).contains("use-case")
    }

    @Test
    fun `collects state holder and hiltViewModel default into mvvm group`() {
        val diagram = analyze(
            """
            package com.example

            class HomeUiState

            class HomeViewModel {
                val state: StateFlow<HomeUiState> = TODO()
            }

            @Composable
            fun HomeScreen(viewModel: HomeViewModel = hiltViewModel()) = Unit
            """.trimIndent(),
        )

        val group = diagram.patterns.single { it.pattern == PatternKind.MVVM }
        assertThat(group.evidence.map { it.kind.name }).contains("STATE_HOLDER", "STRUCTURE")
        assertThat(diagram.types.first { it.id == "com.example.HomeUiState" }.roles).contains("ui-state")
    }

    @Test
    fun `does not assign ui-state role to domain model referenced inside state holder`() {
        val diagram = analyze(
            """
            package com.example

            class DomainModel

            class HomeViewModel {
                val state: StateFlow<DomainModel> = TODO()
            }
            """.trimIndent(),
        )

        assertThat(diagram.types.first { it.id == "com.example.DomainModel" }.roles).isEmpty()
    }

    @Test
    fun `detects mvi intent dispatch method on store`() {
        val diagram = analyze(
            """
            package com.example

            class FeedUiState
            class FeedIntent

            class FeedStore {
                val state: StateFlow<FeedUiState> = TODO()
                fun onEvent(action: FeedIntent) = Unit
            }
            """.trimIndent(),
        )

        val group = diagram.patterns.single { it.pattern == PatternKind.MVI }
        assertThat(group.evidence.map { it.kind.name }).contains("STATE_HOLDER", "STRUCTURE")
        assertThat(diagram.types.first { it.id == "com.example.FeedIntent" }.roles).contains("ui-intent")
    }

    @Test
    fun `detects di module with inject constructor on referenced type`() {
        val diagram = analyze(
            """
            package com.example

            @Module
            @InstallIn(SingletonComponent::class)
            abstract class AppModule {
                @Binds
                abstract fun bind(impl: ApiImpl): Api
            }

            interface Api
            class ApiImpl @Inject constructor() : Api
            """.trimIndent(),
        )

        val group = diagram.patterns.single { it.pattern == PatternKind.DI }
        assertThat(group.evidence.map { it.kind.name }).contains("ANNOTATION", "EDGE", "STRUCTURE")
    }

    private fun analyze(source: String): archmap.model.ArchitectureDiagram {
        val src = tempDir.resolve("src/main/kotlin/com/example")
        Files.createDirectories(src)
        Files.writeString(src.resolve("Sample.kt"), source)

        val descriptor = GradleModelDescriptor(
            projectDir = tempDir.toAbsolutePath().normalize().toString(),
            modules = listOf(
                GradleModuleDescriptor(
                    gradlePath = ":app",
                    kind = GradleModuleKind.JVM,
                    sourceRoots = listOf(tempDir.resolve("src/main/kotlin").toString()),
                    classpath = emptyList(),
                    jdkHome = System.getProperty("java.home"),
                ),
            ),
        )
        return SourceAnalyzer().analyze(descriptor, "sample")
    }
}
