package gg.moru.mangchi.core

import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path

/**
 * What the player has changed in one language, as a file has it: that of the game, one to go back to, or one that somebody
 * hands on.
 *
 * @property left how many it had that no text can be made of
 */
internal class EditFile(
    val edits: List<Edit>, val draft: Draft? = null, val name: String? = null, val modpack: String? = null, val at: Long? = null, val left: Int = 0,
) {
    fun write(to: Path, language: String) = write(to, bytes(language))

    fun bytes(language: String): ByteArray {
        val root = linkedMapOf<String, Any?>("format" to FORMAT, "language" to language, "name" to name, "modpack" to modpack, "at" to at)
        root["edits"] = edits.map { edit ->
            said("key" to edit.key, "mod" to edit.mod, "source" to edit.source, "before" to edit.before, "text" to edit.text, "at" to edit.at)
        }
        root["draft"] = draft?.let { mapOf("key" to it.key, "text" to it.text) }
        return StringBuilder().also { Json.write(root.filterValues { it != null }, it) }.toString().toByteArray()
    }

    private fun said(vararg values: Pair<String, Any?>) = values.filter { it.second != null }.toMap(LinkedHashMap())

    companion object {
        private const val MOST_BYTES = 16 shl 20
        private const val MOST_EDITS = 100_000

        /** @param isOwn one that this mod has kept, however much is in it */
        @Throws(Unreadable::class)
        fun read(from: Path, language: String, isOwn: Boolean): EditFile {
            val bytes = try {
                if (!isOwn && Files.size(from) > MOST_BYTES) throw Unreadable(Unreadable.Reason.TOO_LARGE)
                Files.readAllBytes(from)
            } catch (known: Unreadable) {
                throw known
            } catch (gone: IOException) {
                throw Unreadable(Unreadable.Reason.GONE)
            }
            val root = try {
                Json.read(String(bytes, Charsets.UTF_8)) as? Map<*, *>
            } catch (damaged: JsonError) {
                null
            }
            val format = root?.get("format") as? Long
            val edits = root?.get("edits") as? List<*>
            val of = root?.get("language") as? String
            when {
                format != null && format > FORMAT -> throw Unreadable(Unreadable.Reason.TOO_NEW)
                format == null || edits == null || of == null -> throw Unreadable(Unreadable.Reason.NOT_OURS)
                of != language -> throw Unreadable(Unreadable.Reason.OTHER_LANGUAGE, of)
                !isOwn && edits.size > MOST_EDITS -> throw Unreadable(Unreadable.Reason.TOO_MANY)
            }
            val read = edits.orEmpty().mapNotNull(::edit)
            return EditFile(read, draft(root["draft"]), root["name"] as? String, root["modpack"] as? String, root["at"] as? Long, edits.orEmpty().size - read.size)
        }

        private fun edit(value: Any?): Edit? {
            val parts = value as? Map<*, *> ?: return null
            val key = parts["key"] as? String ?: return null
            val source = parts["source"] as? String ?: return null
            val text = Pieces.readable(source, parts["text"] as? String ?: return null)
            // Somebody may have written in it by hand.
            if (Pieces.unlike(source, text) != null) return null
            return Edit(key, parts["mod"] as? String ?: "", source, parts["before"] as? String, text, parts["at"] as? Long ?: 0)
        }

        private fun draft(value: Any?): Draft? {
            val parts = value as? Map<*, *> ?: return null
            return Draft(parts["key"] as? String ?: return null, parts["text"] as? String ?: return null)
        }
    }
}
