package archmap.analyzer.patterns

import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtClassOrObject
import org.jetbrains.kotlin.psi.KtDeclaration
import org.jetbrains.kotlin.psi.KtDeclarationContainer
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtParameter
import org.jetbrains.kotlin.psi.KtProperty

object PatternFactCollector {
    private val STATE_HOLDER_CONTAINERS = setOf(
        "MutableStateFlow", "StateFlow", "MutableLiveData", "LiveData",
        "MutableState", "State", "MutableSharedFlow", "SharedFlow",
    )
    private val INVOKE_STYLE_NAMES = setOf("invoke", "execute", "run", "perform")
    private val DISPATCH_METHOD_NAMES = setOf(
        "dispatch", "onIntent", "onEvent", "handle", "reduce", "process", "sendIntent", "submitIntent",
    )
    private val INTENT_SUFFIXES = listOf("Intent", "Action", "Event")

    fun collect(declaration: KtDeclaration): TypeFacts {
        val annotations = declaration.annotationEntries
            .mapNotNull { it.shortName?.asString() }
            .toSet()

        val supertypes = mutableSetOf<String>()
        (declaration as? KtClassOrObject)?.superTypeListEntries?.forEach { entry ->
            val reference = entry.typeReference?.text?.substringBefore('<')?.trim() ?: return@forEach
            if (reference.isBlank()) return@forEach
            supertypes += reference
            supertypes += reference.substringAfterLast('.')
        }

        val members = (declaration as? KtDeclarationContainer)?.declarations.orEmpty()
        val functions = members.filterIsInstance<KtNamedFunction>()
            .filter { it.modifierList?.hasModifier(KtTokens.PRIVATE_KEYWORD) != true }
        val properties = members.filterIsInstance<KtProperty>()
        val parameters = collectValueParameters(declaration)

        val invokeStyleCallables = functions.filter { function ->
            val name = function.name
            name != null && name in INVOKE_STYLE_NAMES &&
                (name != "invoke" || function.modifierList?.hasModifier(KtTokens.OPERATOR_KEYWORD) == true)
        }

        val dispatchFunctions = functions.filter { function ->
            function.name in DISPATCH_METHOD_NAMES && function.valueParameters.any { param ->
                val typeName = simpleTypeName(param.typeReference?.text)
                INTENT_SUFFIXES.any { typeName.endsWith(it, ignoreCase = true) }
            }
        }

        val hasInjectConstructor = (declaration as? KtClassOrObject)?.let { classOrObject ->
            val constructorAnnotations = classOrObject.primaryConstructor?.annotationEntries.orEmpty() +
                classOrObject.secondaryConstructors.flatMap { it.annotationEntries }
            constructorAnnotations.any { it.shortName?.asString() == "Inject" }
        } ?: false

        return TypeFacts(
            annotations = annotations,
            supertypes = supertypes,
            hasInvokeStyleCallable = invokeStyleCallables.size == 1,
            hasIntentDispatchMethod = dispatchFunctions.isNotEmpty(),
            intentDispatchParameterTypes = dispatchFunctions
                .flatMap { it.valueParameters }
                .mapNotNull { simpleTypeName(it.typeReference?.text) }
                .toSet(),
            stateHolders = properties.mapNotNull { stateHolderOf(it) },
            usesViewModelFactoryDefault = parameters.any { parameter ->
                val default = parameter.defaultValue?.text.orEmpty()
                "hiltViewModel(" in default || "viewModel(" in default
            },
            hasInjectConstructor = hasInjectConstructor,
        )
    }

    private fun collectValueParameters(declaration: KtDeclaration): List<KtParameter> {
        return when (declaration) {
            is KtNamedFunction -> declaration.valueParameters
            is KtClassOrObject -> declaration.primaryConstructor?.valueParameters.orEmpty()
            else -> emptyList()
        }
    }

    private fun stateHolderOf(property: KtProperty): StateHolderFact? {
        val text = property.typeReference?.text ?: return null
        val container = STATE_HOLDER_CONTAINERS.firstOrNull { containsWord(text, it) } ?: return null
        val innerStart = text.indexOf('<')
        val innerEnd = text.lastIndexOf('>')
        if (innerStart < 0 || innerEnd <= innerStart) return null
        val inner = text.substring(innerStart + 1, innerEnd)
        val names = SIMPLE_TYPE_NAME_REGEX.findAll(inner)
            .map { it.value }
            .filter { it !in STATE_HOLDER_CONTAINERS }
            .toSet()
        return StateHolderFact(container = container, referencedTypeNames = names)
    }

    private fun simpleTypeName(text: String?): String {
        if (text == null) return ""
        return text.substringBefore('<').trim().substringAfterLast('.').removeSuffix("?")
    }

    private fun containsWord(text: String, word: String): Boolean {
        val index = text.indexOf(word)
        if (index < 0) return false
        val beforeOk = index == 0 || !text[index - 1].isLetterOrDigit()
        val afterIndex = index + word.length
        val afterOk = afterIndex == text.length || !text[afterIndex].isLetterOrDigit()
        return beforeOk && afterOk
    }

    private val SIMPLE_TYPE_NAME_REGEX = Regex("\\b[A-Z][A-Za-z0-9_]*\\b")
}
