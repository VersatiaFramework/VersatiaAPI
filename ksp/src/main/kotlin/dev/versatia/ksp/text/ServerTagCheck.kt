package dev.versatia.ksp.text

import dev.versatia.ksp.di.BeanDeclaration
import dev.versatia.ksp.di.BeanProblem
import dev.versatia.ksp.di.combinationsOf
import dev.versatia.ksp.di.quoted
import dev.versatia.ksp.di.requiredPlugins
import dev.versatia.text.ArgumentTag
import dev.versatia.text.TextProcessors

/**
 * Compile-time checks of the beans `@ServerTag` makes: each implements `ArgumentTag` and names its
 * tag on the annotation itself, with a name a tag may have; and two of them add one name only if
 * exactly one is `@Primary` wherever `@ConditionalOnPlugin` lets both exist, the rule the runtime
 * applies between plugins. MiniMessage's own names are left to the runtime, which knows them. See
 * docs/enhancements.md.
 */
internal object ServerTagCheck {
    private val argumentTag = ArgumentTag::class.java.name
    private val validName = Regex("[A-Za-z0-9_-]+")
    private const val RESERVED = "versatia-"

    fun validate(beans: List<BeanDeclaration>): List<BeanProblem> {
        val problems = mutableListOf<BeanProblem>()
        val byName = LinkedHashMap<String, MutableList<BeanDeclaration>>()
        for (bean in beans.filter { bean -> bean.enhancements.any { it.processorClass == TextProcessors.SERVER_TAG } }) {
            val problem = problemOf(bean)
            if (problem != null) problems += BeanProblem(bean.node, problem) else byName.getOrPut(nameOf(bean)!!.lowercase()) { mutableListOf() } += bean
        }
        for ((name, adding) in byName) if (adding.size > 1) ambiguity(name, adding)?.let { problems += BeanProblem(adding.last().node, it) }
        return problems
    }

    private fun nameOf(bean: BeanDeclaration) = bean.scope.arguments["name"] as? String

    private fun problemOf(bean: BeanDeclaration): String? {
        val type = bean.type.simpleNames.joinToString(".")
        val name = nameOf(bean)
        return when {
            bean.assignableTypes.none { it.canonicalName == argumentTag } ->
                "$type carries @ServerTag but is no ArgumentTag; implement it, as in class $type : ArgumentTag"
            name == null -> "$type must carry @ServerTag itself, which names the tag: @ServerTag(\"${bean.type.simpleName.lowercase()}\")"
            !validName.matches(name) -> "@ServerTag(\"$name\") on $type names no tag; use letters, digits, '_' and '-'"
            name.lowercase().startsWith(RESERVED) -> "@ServerTag(\"$name\") on $type starts with \"$RESERVED\", which Versatia keeps for its own tags; choose another name"
            else -> null
        }
    }

    /** Why the beans adding [name] can be ambiguous, or null when one of them is chosen wherever several exist. */
    private fun ambiguity(name: String, adding: List<BeanDeclaration>): String? {
        val conditions = adding.associateWith { it.annotations.requiredPlugins() }
        for (enabled in combinationsOf(conditions.values.flatten().distinct())) {
            val present = adding.filter { enabled.containsAll(conditions.getValue(it)) }
            val primaries = present.filter { it.primary }
            if (present.size < 2 || primaries.size == 1) continue
            val condition = if (enabled.isEmpty()) "" else " while ${enabled.quoted()} ${if (enabled.size == 1) "is" else "are"} enabled"
            val prefix = "The server tag \"$name\" is added by several beans$condition: ${present.joinToString { it.type.canonicalName }}"
            return if (primaries.isEmpty()) "$prefix; mark the one to use @Primary, or remove the others"
            else "$prefix, and several are @Primary: ${primaries.joinToString { it.type.canonicalName }}; keep @Primary on one"
        }
        return null
    }
}
