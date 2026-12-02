package ch.opumlabs.opumbrowser.main

import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings

/**
 * Tables of the news topic menu (DialogNewsMenu, Compose since 2026-11-17): [labels] topic names, [icons] / [badges] the
 * icons, and [colors] circle colours for the current topic (ZtwoSettings.newsTopic.value). The RecyclerView
 * adapter part (rows with `MyCircleView`) is gone.
 */
class NewsMenuAdapter private constructor() {
    companion object {
        val labels: IntArray = intArrayOf(
            R.string.news_topic_headline,
            R.string.news_topic_world,
            R.string.news_topic_nation,
            R.string.news_topic_business,
            R.string.news_topic_tech,
            R.string.news_topic_enter,
            R.string.news_topic_sports,
            R.string.news_topic_science,
            R.string.news_topic_health,
            R.string.search_url
        )
        val icons: IntArray = intArrayOf(
            R.drawable.outline_newspaper_black_24,
            R.drawable.outline_public_black_24,
            R.drawable.outline_travel_explore_black_24,
            R.drawable.outline_monitoring_black_24,
            R.drawable.outline_rocket_launch_black_24,
            R.drawable.outline_movie_filter_black_24,
            R.drawable.outline_sports_handball_black_24,
            R.drawable.outline_biotech_black_24,
            R.drawable.outline_cardiology_black_24,
            R.drawable.outline_search_black_24
        )
        val badges: IntArray = intArrayOf(
            R.drawable.outline_newspaper_white_24,
            R.drawable.outline_public_white_24,
            R.drawable.outline_travel_explore_white_24,
            R.drawable.outline_monitoring_white_24,
            R.drawable.outline_rocket_launch_white_24,
            R.drawable.outline_movie_filter_white_24,
            R.drawable.outline_sports_handball_white_24,
            R.drawable.outline_biotech_white_24,
            R.drawable.outline_cardiology_white_24,
            R.drawable.outline_search_white_24
        )
        val colors: IntArray = intArrayOf(
            -65536,
            0xFFC51162.toInt(),
            0xFF6200EA.toInt(),
            0xFF2962FF.toInt(),
            0xFF00B8D4.toInt(),
            0xFF00C853.toInt(),
            0xFF827717.toInt(),
            -37120,
            0xFFDD2C00.toInt(),
            0xFF757575.toInt()
        )
    }
}
