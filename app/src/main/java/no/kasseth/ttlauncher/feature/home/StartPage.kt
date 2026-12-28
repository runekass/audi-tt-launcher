package no.kasseth.ttlauncher.feature.home

/*
 * The home screen's pages: first the fixed map start page, then the saved widget pages, one swipe away.
 * The saved pages and the database do not know about the map page. Plain Kotlin, so it can be tested.
 */

/** The map start page is always the first. */
const val MapPageIndex = 0

/** The pages to swipe through: the map page and the saved ones. */
fun pagerPageCount(savedPages: Int): Int = savedPages + 1

/** The saved page shown at [pagerPage], or null on the map page. */
fun savedPageAt(pagerPage: Int): Int? = (pagerPage - 1).takeIf { it >= 0 }

/**
 * Whether the page at [pagerPage] may have a Google map: only the page shown ([currentPage]), so there is
 * never more than one map, even while a swipe shows two pages.
 */
fun mayShowMap(pagerPage: Int, currentPage: Int): Boolean = pagerPage == currentPage

/**
 * What the dock's Map button does: on the map page it opens the Navigation screen; from anywhere else it
 * leads to the map page.
 */
enum class MapButtonAction { OPEN_NAVIGATION, SHOW_MAP_PAGE }

fun mapButtonAction(onHomeScreen: Boolean, currentPage: Int, mapFullscreen: Boolean): MapButtonAction =
    if (onHomeScreen && currentPage == MapPageIndex && !mapFullscreen) {
        MapButtonAction.OPEN_NAVIGATION
    } else {
        MapButtonAction.SHOW_MAP_PAGE
    }
