package dev.versatia.ksp

import dev.versatia.Phase
import dev.versatia.di.BeanProcessors
import dev.versatia.engine.descriptor.AnnotationOccurrence
import dev.versatia.text.ServerTag
import dev.versatia.text.TextProcessors
import com.tschuchort.compiletesting.KotlinCompilation
import com.tschuchort.compiletesting.SourceFile
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import org.jetbrains.kotlin.compiler.plugin.ExperimentalCompilerApi

/** `@ServerTag` beans: what the descriptor records of them and the names and conflicts KSP rejects. */
@OptIn(ExperimentalCompilerApi::class)
class ServerTagTest : ProcessorTest() {
    private fun tags(code: String) = SourceFile.kotlin(
        "Tags.kt",
        """
        package com.example.alpha

        import dev.versatia.ConditionalOnPlugin
        import dev.versatia.di.Primary
        import dev.versatia.text.ArgumentTag
        import dev.versatia.text.Arguments
        import dev.versatia.text.ServerTag
        import net.kyori.adventure.text.minimessage.Context
        import net.kyori.adventure.text.minimessage.tag.Tag
        import net.kyori.adventure.text.minimessage.tag.resolver.ArgumentQueue

        abstract class SimpleTag : ArgumentTag {
            override fun resolve(arguments: ArgumentQueue, context: Context, values: Arguments): Tag? = null
        }

        $code
        """,
    )

    @Test
    fun `a server tag is a local bean recording its name`() {
        val result = compile(
            tags(
                """
                @dev.versatia.di.LocalBean
                class Names

                @ServerTag("item")
                class ItemTag(val names: Names) : SimpleTag()
                """,
            ),
        )

        assertEquals(KotlinCompilation.ExitCode.OK, result.exitCode, result.messages)
        val tag = result.descriptor().elements.filter { it.target.className == "com.example.alpha.ItemTag" }
        assertEquals(listOf(TextProcessors.SERVER_TAG, BeanProcessors.LOCAL), tag.map { it.processorClass })
        assertEquals(setOf(Phase.PLUGIN_START_ONLY), tag.map { it.phase }.toSet())
        assertEquals(AnnotationOccurrence(ServerTag::class.java.name, mapOf("name" to "item")), tag.first().annotation)
    }

    @Test
    fun `rejects a server tag that is no tag or names none`() {
        val result = compile(
            tags(
                """
                @ServerTag("plain")
                class NoTag

                @ServerTag("two words")
                class SpacedTag : SimpleTag()

                @ServerTag("Versatia-value")
                class ReservedTag : SimpleTag()
                """,
            ),
        )

        assertEquals(KotlinCompilation.ExitCode.COMPILATION_ERROR, result.exitCode)
        assertContains(result.messages, "NoTag carries @ServerTag but is no ArgumentTag; implement it, as in class NoTag : ArgumentTag")
        assertContains(result.messages, "@ServerTag(\"two words\") on SpacedTag names no tag; use letters, digits, '_' and '-'")
        assertContains(result.messages, "@ServerTag(\"Versatia-value\") on ReservedTag starts with \"versatia-\", which Versatia keeps for its own tags")
    }

    @Test
    fun `two server tags of one name, in either case, need exactly one Primary wherever both exist`() {
        val ambiguous = compile(
            tags(
                """
                @ServerTag("gender")
                class GenderTag : SimpleTag()

                @ServerTag("Gender") @ConditionalOnPlugin("Characters")
                class CharacterGenderTag : SimpleTag()
                """,
            ),
        )
        assertEquals(KotlinCompilation.ExitCode.COMPILATION_ERROR, ambiguous.exitCode)
        assertContains(
            ambiguous.messages,
            "The server tag \"gender\" is added by several beans while \"Characters\" is enabled: com.example.alpha.GenderTag, com.example.alpha.CharacterGenderTag; " +
                "mark the one to use @Primary",
        )

        val chosen = compile(
            tags(
                """
                @ServerTag("gender")
                class GenderTag : SimpleTag()

                @ServerTag("gender") @ConditionalOnPlugin("Characters") @Primary
                class CharacterGenderTag : SimpleTag()
                """,
            ),
        )
        assertEquals(KotlinCompilation.ExitCode.OK, chosen.exitCode, chosen.messages)
        assertFalse("is added by several beans" in chosen.messages)
    }
}
