package no.kasseth.ttlauncher.feature.radio

/** How many favourites, or shows, the bar at the bottom of the media screen holds at a time. */
const val PerPage = 5

/** The number of pages for [count] items; one page when there are none. */
fun pageCount(count: Int, perPage: Int = PerPage): Int = if (count <= 0) 1 else (count + perPage - 1) / perPage

/** The page holding item [index]; null when there is no such item, such as a station that is no favourite. */
fun pageOf(index: Int, count: Int, perPage: Int = PerPage): Int? = if (index in 0 until count) index / perPage else null

/** [page] kept within the pages there are, as when favourites are removed while a later page is shown. */
fun clampPage(page: Int, count: Int, perPage: Int = PerPage): Int = page.coerceIn(0, pageCount(count, perPage) - 1)

/** The indexes of the items on [page]. */
fun pageItems(page: Int, count: Int, perPage: Int = PerPage): IntRange {
    val p = clampPage(page, count, perPage)
    return (p * perPage) until minOf(count, (p + 1) * perPage)
}
