package dev.versatia.text

import dev.versatia.Phase
import dev.versatia.VersatiaEnhancement
import dev.versatia.di.LocalBean

/**
 * Adds a MiniMessage tag, `<name:...>`, to the texts of every plugin on the server: the annotated
 * class implements [ArgumentTag], `class ItemTag(...) : ArgumentTag`, and is a local bean of its
 * plugin, so its constructor is injected and `@ConditionalOnPlugin` and `@Primary` apply. It is in
 * use from the moment the plugin's beans exist, before its start functions run, until the plugin
 * stops; a reload keeps it, like every bean.
 *
 * In a plugin's texts a tag it registers with [Text.tag] wins over a server tag of the same name.
 * A style takes no arguments, so a server tag written without them yields to a style of its name:
 * `<money>{amount}</money>` is the style, `<money:5>` the tag. [name] is read in either case, as
 * MiniMessage reads names; it cannot be one of MiniMessage's own tags or start with `versatia-`. Two plugins
 * adding one name fail the start of the second one, unless exactly one of them is `@Primary`.
 * See https://versatia.dev/docs/messages/arguments#server-tags.
 */
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.BINARY)
@LocalBean
@VersatiaEnhancement(TextProcessors.SERVER_TAG, enhancementPhase = Phase.PLUGIN_START_ONLY)
annotation class ServerTag(val name: String)
