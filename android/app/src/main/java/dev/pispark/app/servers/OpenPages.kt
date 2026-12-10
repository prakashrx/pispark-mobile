package dev.pispark.app.servers

/** How many servers keep their page loaded, so switching back is instant and lands where it was. */
const val KEPT = 3

/**
 * A server's page kept loaded: the address it opened on ([start]), one of its screens to show next ([go]) and
 * something shared to hand it ([share]) until the page has them, the screen it is on ([where]), and whether it
 * says where it scrolls sideways itself ([touch]), so a swipe anywhere on it moves between servers.
 */
data class OpenPage(
    val id: String,
    val start: String,
    val go: String? = null,
    val share: String? = null,
    val where: String? = null,
    val touch: Boolean = false,
)

/** The servers' pages kept loaded, the latest first and at most [KEPT]: one value, changed only by its own steps. */
data class OpenPages(
    val pages: List<OpenPage> = emptyList(),
) {
    operator fun get(id: String) = pages.find { it.id == id }

    /**
     * [server]'s page, first. One not loaded opens on [start] (a pairing link), else on [route], else where it was
     * last ([place]); one loaded already is asked to show [route].
     */
    fun show(
        server: Server,
        start: String? = null,
        route: String? = null,
        place: String? = null,
    ): OpenPages {
        val page =
            this[server.id]?.let { if (route != null) it.copy(go = route) else it }
                ?: OpenPage(server.id, start ?: (route ?: place)?.let { "${server.origin}/$it" } ?: "${server.origin}/")
        return OpenPages((listOf(page) + pages.filterNot { it.id == server.id }).take(KEPT))
    }

    /** Only the pages of servers still in the app. */
    fun keeping(servers: List<Server>): OpenPages {
        val ids = servers.map { it.id }.toSet()
        return if (pages.all { it.id in ids }) this else OpenPages(pages.filter { it.id in ids })
    }

    fun shared(
        id: String,
        text: String?,
    ) = edit(id) { it.copy(share = text) }

    /** The page has opened what it was asked to. */
    fun gone(id: String) = edit(id) { it.copy(go = null) }

    fun at(
        id: String,
        route: String,
    ) = edit(id) { it.copy(where = route) }

    fun touch(
        id: String,
        yes: Boolean,
    ) = edit(id) { it.copy(touch = yes) }

    private fun edit(
        id: String,
        change: (OpenPage) -> OpenPage,
    ) = OpenPages(pages.map { if (it.id == id) change(it) else it })
}
