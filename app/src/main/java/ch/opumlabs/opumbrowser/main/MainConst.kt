package ch.opumlabs.opumbrowser.main

import ch.opumlabs.opumbrowser.list.FileType
import ch.opumlabs.opumbrowser.R as AppR
import android.os.Build
import java.nio.charset.Charset

object MainConst {
    val moreIconsDark: IntArray
    val engineOrderKo: IntArray
    val engineNames: IntArray
    val engineIcons: IntArray
    val engineUrls: Array<String?>
    val agentNames: Array<String?>
    val knownSites: Array<String?>
    val loginWords: Array<String?>
    val defaultCharset: String?
    val screenOffNames: IntArray
    val screenOffInfos: IntArray
    val scrollPosValues: IntArray
    val scrollPosNames: IntArray
    val colourKinds: IntArray
    val videoSizeNames: IntArray
    val cookieValues: IntArray
    val cookieNames: IntArray
    val shotValues: IntArray
    val shotNames: IntArray
    val secretUseValues: IntArray
    val secretUseNames: IntArray
    val filterValues: IntArray
    val filterNames: IntArray
    val lockValues: IntArray
    val lockNames: IntArray
    val localeList: Array<Array<String>>
    val isApi28: Boolean
    val iconColors: IntArray
    val isApi33: Boolean
    val folderIcons: IntArray
    val isApi30: Boolean
    val searchIcons: IntArray
    val isApi30Insets: Boolean
    val viewModeNames: IntArray
    val placeholderWords: Array<String>
    val imageSizeNames: IntArray
    val linkMenuValues: IntArray
    val imageSizeInfos: IntArray
    val linkMenuNames: IntArray
    val linkMenuIconsBlack: IntArray
    val linkMenuIconsDark: IntArray
    val downFilterValues: IntArray
    val imageMenuValues: IntArray
    val downFilterNames: IntArray
    val imageMenuNames: IntArray
    val imageMenuIconsBlack: IntArray
    val imageMenuIconsDark: IntArray
    val presetColors: IntArray
    val presetPositions: FloatArray
    val gradientColors: IntArray

    /** The transparency (%) a button on the page starts with (2026-11-26; 0 before, with lavender as the colour). */
    const val BUTTON_ALPHA = 15

    /** The lavender that was the default button colour until 2026-11-26 (now slate, [gradientColors] 5). */
    const val OLD_LAVENDER = 0xFFA6A9EA.toInt()

    /** Near-white of list and tile icons (light icon colour, background of letter icons). */
    const val ICON_LIGHT = 0xFFF8F8F8.toInt()

    /** Near-white text and icons on dark bars and pages. */
    const val TEXT_LIGHT = 0xFFFAFAFA.toInt()

    /** Light grey behind the home page tiles. */
    const val HOME_BG_LIGHT = 0xFFF6F6F6.toInt()

    /** Warning red (Material red 500): failed paths, out-of-range values. */
    const val WARN_RED = 0xFFF44336.toInt()

    /** "Not read yet" marker for a screen brightness. */
    const val BRIGHTNESS_UNSET = -123456
    val gradientColorsAlt: IntArray
    val tabColors: IntArray
    val tabColorsFill: IntArray
    val headColors: IntArray
    val backColors: IntArray
    val mainMenuNames: IntArray
    val mainMenuIconsBlack: IntArray
    val mainMenuIconsDark: IntArray
    val moreIconsBlack: IntArray

    init {
        val sdk = Build.VERSION.SDK_INT
        isApi28 = sdk >= 28
        isApi33 = sdk >= 33
        val api30 = sdk >= 30
        isApi30 = api30
        isApi30Insets = api30
        placeholderWords = arrayOf<String>(
            "bg_white",
            "blank.",
            "favicon",
            "loading",
            "logo",
            "nopicture",
            "transparen"
        )
        linkMenuValues = intArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12)
        linkMenuNames = intArrayOf(AppR.string.list_menu, AppR.string.preview, AppR.string.open_url, AppR.string.new_url, AppR.string.group_url, AppR.string.back_url, AppR.string.secret_tab, AppR.string.copy_url, AppR.string.share_url, AppR.string.copy_text, AppR.string.open_with, AppR.string.block_link, AppR.string.block_area)
        linkMenuIconsBlack = intArrayOf(AppR.drawable.outline_menu_black_24, AppR.drawable.outline_visibility_black_24, AppR.drawable.outline_open_in_new_black_24, AppR.drawable.outline_add_box_black_24, AppR.drawable.outline_library_add_black_24, AppR.drawable.outline_flip_to_back_black_24, AppR.drawable.outline_secret_mode_black_24, AppR.drawable.outline_link_black_24, AppR.drawable.outline_share_black_24, AppR.drawable.outline_content_copy_black_24, AppR.drawable.outline_apps_black_24, AppR.drawable.outline_block_black_24, AppR.drawable.outline_remove_selection_black_24)
        linkMenuIconsDark = intArrayOf(AppR.drawable.outline_menu_dark_24, AppR.drawable.outline_visibility_dark_24, AppR.drawable.outline_open_in_new_dark_24, AppR.drawable.outline_add_box_dark_24, AppR.drawable.outline_library_add_dark_24, AppR.drawable.outline_flip_to_back_dark_24, AppR.drawable.outline_secret_mode_dark_24, AppR.drawable.outline_link_dark_24, AppR.drawable.outline_share_dark_24, AppR.drawable.outline_content_copy_dark_24, AppR.drawable.outline_apps_dark_24, AppR.drawable.outline_block_dark_24, AppR.drawable.outline_remove_selection_dark_24)
        imageMenuValues = intArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12)
        imageMenuNames = intArrayOf(
            AppR.string.list_menu,
            AppR.string.preview_image,
            AppR.string.view_image,
            AppR.string.tab_image,
            AppR.string.down_image,
            AppR.string.downall_image,
            AppR.string.search_image,
            AppR.string.copy_img_url,
            AppR.string.share_img_url,
            AppR.string.share_image,
            AppR.string.set_wallpaper,
            AppR.string.block_a_image,
            AppR.string.block_area
        )
        imageMenuIconsBlack = intArrayOf(AppR.drawable.outline_menu_black_24, AppR.drawable.outline_visibility_black_24, AppR.drawable.outline_open_in_new_black_24, AppR.drawable.outline_add_box_black_24, AppR.drawable.outline_download_black_24, AppR.drawable.outline_cloud_download_black_24, AppR.drawable.outline_search_black_24, AppR.drawable.outline_link_black_24, AppR.drawable.outline_share_black_24, AppR.drawable.outline_send_black_24, AppR.drawable.outline_wallpaper_black_24, AppR.drawable.outline_hide_image_black_24, AppR.drawable.outline_remove_selection_black_24)
        imageMenuIconsDark = intArrayOf(AppR.drawable.outline_menu_dark_24, AppR.drawable.outline_visibility_dark_24, AppR.drawable.outline_open_in_new_dark_24, AppR.drawable.outline_add_box_dark_24, AppR.drawable.outline_download_dark_24, AppR.drawable.outline_cloud_download_dark_24, AppR.drawable.outline_search_dark_24, AppR.drawable.outline_link_dark_24, AppR.drawable.outline_share_dark_24, AppR.drawable.outline_send_dark_24, AppR.drawable.outline_wallpaper_dark_24, AppR.drawable.outline_hide_image_dark_24, AppR.drawable.outline_remove_selection_dark_24)
        presetColors = intArrayOf(-1, 0xFFFF0000.toInt(), 0xFFFF7F00.toInt(), 0xFFFFFF00.toInt(), 0xFF00FF00.toInt(), 0xFF0000FF.toInt(), 0xFF00007F.toInt(), 0xFF000000.toInt())
        presetPositions = floatArrayOf(0.0f, 0.1429f, 0.2858f, 0.4287f, 0.5716f, 0.7145f, 0.8574f, 1.0f)
        gradientColors = intArrayOf(
            0xFFFF0000.toInt(),
            0xFFFB8C00.toInt(),
            0xFF8E24AA.toInt(),
            0xFFC0CA33.toInt(),
            0xFF7CB342.toInt(),
            0xFF455A64.toInt(),
            0xFF3949AB.toInt(),
            0xFF000000.toInt()
        )
        gradientColorsAlt = intArrayOf(0xFFFF0000.toInt(), 0xFFFB8C00.toInt(), 0xFF8E24AA.toInt(), -256, 0xFFC0CA33.toInt(), 0xFF7CB342.toInt(), 0xFFA6A9EA.toInt(), 0xFF3949AB.toInt())
        tabColors = intArrayOf(
            0xFFFF0000.toInt(),
            0xFFFB8C00.toInt(),
            0xFF8E24AA.toInt(),
            0xFF689F38.toInt(),
            0xFF1B5E20.toInt(),
            0xFFA6A9EA.toInt(),
            0xFF3949AB.toInt(),
            0xFF616161.toInt(),
            0xFF424242.toInt(),
            0xFF000000.toInt()
        )
        tabColorsFill = intArrayOf(
            0xFFD50000.toInt(),
            -37632,
            0xFF4A148C.toInt(),
            0xFF689F38.toInt(),
            0xFF1B5E20.toInt(),
            0xFF5C6BC0.toInt(),
            0xFF3949AB.toInt(),
            0xFF616161.toInt(),
            0xFF424242.toInt(),
            0xFF000000.toInt()
        )
        headColors = intArrayOf(
            0xFFE53935.toInt(),
            0xFFD32F2F.toInt(),
            0xFFC62828.toInt(),
            0xFFB71C1C.toInt(),
            0xFFD81B60.toInt(),
            0xFFC2185B.toInt(),
            0xFFAD1457.toInt(),
            0xFF880E4F.toInt(),
            0xFF8E24AA.toInt(),
            0xFF7B1FA2.toInt(),
            0xFF6A1B9A.toInt(),
            0xFF4A148C.toInt(),
            0xFF5E35B1.toInt(),
            0xFF512DA8.toInt(),
            0xFF4527A0.toInt(),
            0xFF311B92.toInt(),
            0xFF3949AB.toInt(),
            0xFF303F9F.toInt(),
            0xFF283593.toInt(),
            0xFF1A237E.toInt(),
            0xFF1E88E5.toInt(),
            0xFF1976D2.toInt(),
            0xFF1565C0.toInt(),
            0xFF0D47A1.toInt(),
            0xFF039BE5.toInt(),
            0xFF0288D1.toInt(),
            0xFF0277BD.toInt(),
            0xFF01579B.toInt(),
            0xFF00ACC1.toInt(),
            0xFF0097A7.toInt(),
            0xFF00838F.toInt(),
            0xFF006064.toInt(),
            0xFF00897B.toInt(),
            0xFF00796B.toInt(),
            0xFF00695C.toInt(),
            0xFF004D40.toInt(),
            0xFF43A047.toInt(),
            0xFF388E3C.toInt(),
            0xFF2E7D32.toInt(),
            0xFF1B5E20.toInt(),
            0xFF7CB342.toInt(),
            0xFF689F38.toInt(),
            0xFF558B2F.toInt(),
            0xFF33691E.toInt(),
            0xFFC0CA33.toInt(),
            0xFFAFB42B.toInt(),
            0xFF9E9D24.toInt(),
            0xFF827717.toInt(),
            0xFF6D4C41.toInt(),
            0xFF5D4037.toInt(),
            0xFF4E342E.toInt(),
            0xFF3E2723.toInt(),
            0xFF546E7A.toInt(),
            0xFF455A64.toInt(),
            0xFF37474F.toInt(),
            0xFF263238.toInt(),
            0xFF616161.toInt(),
            0xFF424242.toInt(),
            0xFF212121.toInt(),
            0xFF000000.toInt()
        )
        backColors = intArrayOf(-1, 0xFFD1D1D1.toInt(), 0xFF919191.toInt(), 0xFF515151.toInt(), 0xFF212121.toInt(), 0xFF000000.toInt())
        mainMenuNames = intArrayOf(
            AppR.string.not_used,
            AppR.string.address_bar,
            AppR.string.list_menu,
            AppR.string.history,
            AppR.string.down_list,
            AppR.string.new_url,
            AppR.string.block_images,
            AppR.string.only_image,
            AppR.string.downall_image,
            AppR.string.capture,
            AppR.string.photo_editor,
            AppR.string.translate,
            AppR.string.share_url,
            AppR.string.add_home_1,
            AppR.string.find_word,
            AppR.string.down_page,
            AppR.string.print_page,
            AppR.string.desk_mode,
            AppR.string.brightness,
            AppR.string.text_size,
            AppR.string.full_screen,
            AppR.string.secret_mode,
            AppR.string.night_mode,
            AppR.string.pdf,
            AppR.string.not_used,
            AppR.string.app_exit,
            AppR.string.prev_page,
            AppR.string.next_page,
            AppR.string.home_page,
            AppR.string.bookmark,
            AppR.string.tab_list,
            AppR.string.reader_mode,
            AppR.string.page_source,
            AppR.string.memo_title,
            AppR.string.not_used,
            AppR.string.refresh,
            AppR.string.prev_tab,
            AppR.string.next_tab,
            AppR.string.delete_tab,
            AppR.string.delete_all_tab,
            AppR.string.clear_data,
            AppR.string.not_used,
            AppR.string.user_agent,
            AppR.string.copy_url,
            AppR.string.search_url,
            AppR.string.add_page,
            AppR.string.onehand_mode,
            AppR.string.text_zoom,
            AppR.string.cookie,
            AppR.string.js_title,
            AppR.string.txt_viewer,
            AppR.string.address_menu,
            AppR.string.open_copied_url,
            AppR.string.voice_title,
            AppR.string.screen_filter,
            AppR.string.move_top,
            AppR.string.move_bot,
            AppR.string.scroll_up,
            AppR.string.scroll_down,
            AppR.string.delete_other_tab,
            AppR.string.tts_mode,
            AppR.string.gesture,
            AppR.string.ads_block,
            AppR.string.add_book,
            AppR.string.video_download,
            AppR.string.setting,
            AppR.string.dark_mode,
            AppR.string.open_with,
            AppR.string.space_title,
            AppR.string.speak_page,
            AppR.string.tab_menu,
            AppR.string.group_url,
            AppR.string.back_url,
            AppR.string.block_area,
            AppR.string.workspaces,
            // 75 this site (page info), 76 restart (2026-11-26, from the menu's header)
            AppR.string.this_site,
            AppR.string.mh_restart,
            // 77 save the page to read later, 78 the read-later list (2026-12-04)
            AppR.string.read_later,
            AppR.string.read_later_list,
            // 79 watch the page for changes, 80 the watched pages (2026-12-04)
            AppR.string.page_watch,
            AppR.string.page_watch_list,
            // 81 the highlights (2026-12-04)
            AppR.string.highlights,
            // 82 bookmark the page without the dialog (2026-12-06)
            AppR.string.bookmark_at_once,
            // 83 the SSH client (2026-12-06; only while it is turned on, MenuCatalog.isHidden)
            AppR.string.ssh_title,
            // 84 split screen: two pages in one tab (2026-12-07, web/PageSplit.kt)
            AppR.string.split_screen,
            // 85 tab previews: the tab bar opens into page pictures (2026-12-11, web/TabBarPreviews.kt)
            AppR.string.tab_previews,
            // 86 this tab's history (2026-12-25, web/TabTrail.kt)
            AppR.string.tab_trail
        )
        mainMenuIconsBlack = intArrayOf(
            AppR.drawable.outline_border_clear_black_24,
            AppR.drawable.outline_menu_black_24,
            AppR.drawable.outline_menu_black_24,
            AppR.drawable.outline_history_black_24,
            AppR.drawable.outline_download_black_24,
            AppR.drawable.outline_add_box_black_24,
            AppR.drawable.outline_hide_image_black_24,
            AppR.drawable.outline_photo_library_black_24,
            AppR.drawable.outline_cloud_download_black_24,
            AppR.drawable.outline_center_focus_weak_black_24,
            AppR.drawable.outline_palette_black_24,
            AppR.drawable.outline_translate_black_24,
            AppR.drawable.outline_share_black_24,
            AppR.drawable.outline_add_to_home_screen_black_24,
            AppR.drawable.outline_find_in_page_black_24,
            AppR.drawable.outline_file_save_black_24,
            AppR.drawable.outline_print_black_24,
            AppR.drawable.outline_desktop_windows_black_24,
            AppR.drawable.outline_brightness_6_black_24,
            AppR.drawable.outline_text_fields_black_24,
            AppR.drawable.outline_fullscreen_black_24,
            AppR.drawable.outline_secret_mode_black_24,
            AppR.drawable.outline_dark_mode_black_24,
            AppR.drawable.outline_local_library_black_24,
            AppR.drawable.outline_live_tv_black_24,
            AppR.drawable.outline_power_settings_new_black_24,
            AppR.drawable.outline_keyboard_arrow_left_black_24,
            AppR.drawable.outline_keyboard_arrow_right_black_24,
            AppR.drawable.outline_home_black_24,
            AppR.drawable.outline_kid_star_2_black_24,
            AppR.drawable.outline_check_box_outline_blank_black_24,
            AppR.drawable.outline_chrome_reader_mode_black_24,
            AppR.drawable.outline_description_black_24,
            AppR.drawable.outline_text_snippet_black_24,
            AppR.drawable.outline_qr_code_black_24,
            AppR.drawable.outline_refresh_black_24,
            AppR.drawable.outline_tab_move_2_black_24,
            AppR.drawable.outline_tab_move_black_24,
            AppR.drawable.outline_disabled_by_default_black_24,
            AppR.drawable.outline_tab_close_black_24,
            AppR.drawable.outline_delete_sweep_black_24,
            AppR.drawable.outline_vpn_key_black_24,
            AppR.drawable.outline_language_black_24,
            AppR.drawable.outline_link_black_24,
            AppR.drawable.outline_search_black_24,
            AppR.drawable.outline_playlist_add_black_24,
            AppR.drawable.outline_swipe_down_black_24,
            AppR.drawable.outline_zoom_in_black_24,
            AppR.drawable.outline_copyright_black_24,
            AppR.drawable.outline_javascript_black_24,
            AppR.drawable.outline_sticky_note_black_24,
            AppR.drawable.outline_article_black_24,
            AppR.drawable.outline_open_in_new_black_24,
            AppR.drawable.outline_mic_black_24,
            AppR.drawable.outline_tonality_black_24,
            AppR.drawable.outline_vertical_align_top_black_24,
            AppR.drawable.outline_vertical_align_bottom_black_24,
            AppR.drawable.outline_keyboard_arrow_up_black_24,
            AppR.drawable.outline_keyboard_arrow_down_black_24,
            AppR.drawable.outline_tab_close_right_black_24,
            AppR.drawable.outline_text_to_speech_black_24,
            AppR.drawable.outline_gesture_black_24,
            AppR.drawable.outline_verified_user_black_24,
            AppR.drawable.baseline_star_add_black_24,
            AppR.drawable.outline_download_for_offline_black_24,
            AppR.drawable.outline_settings_black_24,
            AppR.drawable.outline_format_color_fill_black_24,
            AppR.drawable.outline_apps_black_24,
            AppR.drawable.outline_border_clear_black_24,
            AppR.drawable.outline_campaign_black_24,
            AppR.drawable.outline_filter_none_black_24,
            AppR.drawable.outline_library_add_black_24,
            AppR.drawable.outline_flip_to_back_black_24,
            AppR.drawable.outline_remove_selection_black_24,
            AppR.drawable.outline_workspaces_black_24,
            AppR.drawable.outline_info_black_24,
            AppR.drawable.outline_restart_alt_black_24,
            AppR.drawable.outline_read_later_black_24,
            AppR.drawable.outline_article_black_24,
            AppR.drawable.outline_visibility_black_24,
            AppR.drawable.outline_page_watch_black_24,
            AppR.drawable.outline_highlight_black_24,
            AppR.drawable.baseline_star_bolt_black_24,
            AppR.drawable.outline_terminal_black_24,
            AppR.drawable.outline_split_screen_black_24,
            AppR.drawable.outline_view_carousel_black_24,
            AppR.drawable.outline_tab_trail_black_24
        )
        mainMenuIconsDark = intArrayOf(
            AppR.drawable.outline_border_clear_dark_24,
            AppR.drawable.outline_menu_dark_24,
            AppR.drawable.outline_menu_dark_24,
            AppR.drawable.outline_history_dark_24,
            AppR.drawable.outline_download_dark_24,
            AppR.drawable.outline_add_box_dark_24,
            AppR.drawable.outline_hide_image_dark_24,
            AppR.drawable.outline_photo_library_dark_24,
            AppR.drawable.outline_cloud_download_dark_24,
            AppR.drawable.outline_center_focus_weak_dark_24,
            AppR.drawable.outline_palette_dark_24,
            AppR.drawable.outline_translate_dark_24,
            AppR.drawable.outline_share_dark_24,
            AppR.drawable.outline_add_to_home_screen_dark_24,
            AppR.drawable.outline_find_in_page_dark_24,
            AppR.drawable.outline_file_save_dark_24,
            AppR.drawable.outline_print_dark_24,
            AppR.drawable.outline_desktop_windows_dark_24,
            AppR.drawable.outline_brightness_6_dark_24,
            AppR.drawable.outline_text_fields_dark_24,
            AppR.drawable.outline_fullscreen_dark_24,
            AppR.drawable.outline_secret_mode_dark_24,
            AppR.drawable.outline_dark_mode_dark_24,
            AppR.drawable.outline_local_library_dark_24,
            AppR.drawable.outline_live_tv_dark_24,
            AppR.drawable.outline_power_settings_new_dark_24,
            AppR.drawable.outline_keyboard_arrow_left_dark_24,
            AppR.drawable.outline_keyboard_arrow_right_dark_24,
            AppR.drawable.outline_home_dark_24,
            AppR.drawable.outline_kid_star_2_dark_24,
            AppR.drawable.outline_check_box_outline_blank_dark_24,
            AppR.drawable.outline_chrome_reader_mode_dark_24,
            AppR.drawable.outline_description_dark_24,
            AppR.drawable.outline_text_snippet_dark_24,
            AppR.drawable.outline_qr_code_dark_24,
            AppR.drawable.outline_refresh_dark_24,
            AppR.drawable.outline_tab_move_2_dark_24,
            AppR.drawable.outline_tab_move_dark_24,
            AppR.drawable.outline_disabled_by_default_dark_24,
            AppR.drawable.outline_tab_close_dark_24,
            AppR.drawable.outline_delete_sweep_dark_24,
            AppR.drawable.outline_vpn_key_dark_24,
            AppR.drawable.outline_language_dark_24,
            AppR.drawable.outline_link_dark_24,
            AppR.drawable.outline_search_dark_24,
            AppR.drawable.outline_playlist_add_dark_24,
            AppR.drawable.outline_swipe_down_dark_24,
            AppR.drawable.outline_zoom_in_dark_24,
            AppR.drawable.outline_copyright_dark_24,
            AppR.drawable.outline_javascript_dark_24,
            AppR.drawable.outline_sticky_note_dark_24,
            AppR.drawable.outline_article_dark_24,
            AppR.drawable.outline_open_in_new_dark_24,
            AppR.drawable.outline_mic_dark_24,
            AppR.drawable.outline_tonality_dark_24,
            AppR.drawable.outline_vertical_align_top_dark_24,
            AppR.drawable.outline_vertical_align_bottom_dark_24,
            AppR.drawable.outline_keyboard_arrow_up_dark_24,
            AppR.drawable.outline_keyboard_arrow_down_dark_24,
            AppR.drawable.outline_tab_close_right_dark_24,
            AppR.drawable.outline_text_to_speech_dark_24,
            AppR.drawable.outline_gesture_dark_24,
            AppR.drawable.outline_verified_user_dark_24,
            AppR.drawable.baseline_star_add_dark_24,
            AppR.drawable.outline_download_for_offline_dark_24,
            AppR.drawable.outline_settings_dark_24,
            AppR.drawable.outline_format_color_fill_dark_24,
            AppR.drawable.outline_apps_dark_24,
            AppR.drawable.outline_border_clear_dark_24,
            AppR.drawable.outline_campaign_dark_24,
            AppR.drawable.outline_filter_none_dark_24,
            AppR.drawable.outline_library_add_dark_24,
            AppR.drawable.outline_flip_to_back_dark_24,
            AppR.drawable.outline_remove_selection_dark_24,
            AppR.drawable.outline_workspaces_dark_24,
            AppR.drawable.outline_info_dark_24,
            AppR.drawable.outline_restart_alt_dark_24,
            AppR.drawable.outline_read_later_dark_24,
            AppR.drawable.outline_article_dark_24,
            AppR.drawable.outline_visibility_dark_24,
            AppR.drawable.outline_page_watch_dark_24,
            AppR.drawable.outline_highlight_dark_24,
            AppR.drawable.baseline_star_bolt_dark_24,
            AppR.drawable.outline_terminal_dark_24,
            AppR.drawable.outline_split_screen_dark_24,
            AppR.drawable.outline_view_carousel_dark_24,
            AppR.drawable.outline_tab_trail_dark_24
        )
        moreIconsBlack = intArrayOf(AppR.drawable.outline_more_vert_black_24, AppR.drawable.outline_qr_code_black_24, AppR.drawable.outline_mic_black_24)
        moreIconsDark = intArrayOf(AppR.drawable.outline_more_vert_dark_24, AppR.drawable.outline_qr_code_dark_24, AppR.drawable.outline_mic_dark_24)
        engineOrderKo = intArrayOf(4, 5, 2, 3, 0, 1, 6, 7, 8, 9)
        engineNames = intArrayOf(
            AppR.string.baidu,
            AppR.string.bing,
            AppR.string.daum,
            AppR.string.duckduckgo,
            AppR.string.google,
            AppR.string.naver,
            AppR.string.spage,
            AppR.string.yahoo,
            AppR.string.yandex,
            AppR.string.youtube
        )
        engineIcons = intArrayOf(
            AppR.drawable.baseline_search_baidu,
            AppR.drawable.baseline_search_bing,
            AppR.drawable.baseline_search_daum,
            AppR.drawable.baseline_search_duckduckgo,
            AppR.drawable.baseline_search_google,
            AppR.drawable.baseline_search_naver,
            AppR.drawable.baseline_search_spage,
            AppR.drawable.baseline_search_yahoo,
            AppR.drawable.baseline_search_yandex,
            AppR.drawable.baseline_search_youtube
        )
        engineUrls = arrayOf<String?>(
            "https://www.baidu.com/s?wd=",
            "https://www.bing.com/search?q=",
            "https://search.daum.net/search?w=tot&DA=YZR&t__nil_searchbox=btn&sug=&sugo=&o=&q=",
            "https://duckduckgo.com/?q=",
            "https://www.google.com/search?q=",
            "https://search.naver.com/search.naver?where=nexearch&query=",
            "https://www.startpage.com/sp/search?query=",
            "https://search.yahoo.com/search;_ylt=AsNJlW0_HqFaPWRRY225.umbvZx4?p=",
            "https://www.yandex.com/search/?text=",
            "https://www.youtube.com/results?search_query="
        )
        agentNames = arrayOf<String?>("OPUM Browser", "Android", "iPhone", "iPad")
        knownSites = arrayOf<String?>(
            "afreecatv",
            "baidu",
            "band.us",
            "bing",
            "daum",
            "duckduckgo",
            "facebook",
            "flipboard",
            "google",
            "instagram",
            "kakao",
            "line.me",
            "linkedin",
            "naver",
            "pinterest",
            "reddit",
            "tumblr",
            "twitch",
            "yahoo",
            "yandex",
            "youtube",
            "youtu.be"
        )
        loginWords = arrayOf<String?>("account", "auth", "login", "signin", "signup")
        defaultCharset = Charset.defaultCharset().displayName()
        screenOffNames = intArrayOf(AppR.string.system_name, AppR.string.screen_hour, AppR.string.screen_always)
        screenOffInfos = intArrayOf(AppR.string.screen_info_system, AppR.string.screen_info_hour, 0)
        scrollPosValues = intArrayOf(1, 3, 0)
        scrollPosNames = intArrayOf(
            AppR.string.not_show,
            AppR.string.show_left,
            AppR.string.show_center,
            AppR.string.show_right
        )
        colourKinds = intArrayOf(1, 2, 3, 0)
        videoSizeNames = intArrayOf(AppR.string.size_fit, AppR.string.full_screen, AppR.string.zoom_size)
        cookieValues = intArrayOf(0, 1, 2)
        cookieNames = intArrayOf(AppR.string.always_allow, AppR.string.always_block, AppR.string.block_in_secret)
        shotValues = intArrayOf(0, 1, 2)
        shotNames = intArrayOf(AppR.string.always_allow, AppR.string.always_block, AppR.string.block_back)
        secretUseValues = intArrayOf(1, 2, 0)
        secretUseNames = intArrayOf(AppR.string.not_used, AppR.string.always_use, AppR.string.only_use_secret)
        filterValues = intArrayOf(1, 2, 0)
        filterNames = intArrayOf(AppR.string.not_used, AppR.string.always_use, AppR.string.only_night)
        lockValues = intArrayOf(1, 2, 3, 4, 0)
        lockNames = intArrayOf(
            AppR.string.not_used,
            AppR.string.lock_pattern,
            AppR.string.lock_pin,
            AppR.string.password,
            AppR.string.finger_print
        )
        localeList = arrayOf(
            arrayOf("", "", ""),
            arrayOf("de", "DE", "Deutsch"),
            arrayOf("en", "US", "English"),
            arrayOf("es", "ES", "Español"),
            arrayOf("fr", "FR", "Français"),
            arrayOf("in", "ID", "Bahasa Indonesia"),
            arrayOf("it", "IT", "Italiano"),
            arrayOf("hu", "HU", "Magyar"),
            arrayOf("pl", "PL", "Polski"),
            arrayOf("pt", "PT", "Português (Portugal)"),
            arrayOf("pt", "BR", "Português (Brasil)"),
            arrayOf("ru", "RU", "Русский"),
            arrayOf("vi", "VN", "Tiếng Việt"),
            arrayOf("tr", "TR", "Türkçe"),
            arrayOf("uk", "UA", "Українська"),
            arrayOf("ar", "SA", "العربية"),
            arrayOf("hi", "IN", "हिन्दी"),
            arrayOf("th", "TH", "ไทย"),
            arrayOf("zh", "CN", "中文 (简体)"),
            arrayOf("zh", "TW", "中文 (繁體)"),
            arrayOf("ja", "JP", "日本語"),
            arrayOf("ko", "KR", "한국어")
        )
        iconColors = intArrayOf(
            0xFFFF0000.toInt(),
            0xFFFBC02D.toInt(),
            0xFFE040FB.toInt(),
            0xFF9C27B0.toInt(),
            0xFF673AB7.toInt(),
            0xFF3F51B5.toInt(),
            0xFF0288D1.toInt(),
            0xFF0097A7.toInt(),
            0xFF004D40.toInt(),
            0xFF2E7D32.toInt(),
            0xFF558B2F.toInt(),
            0xFFC0CA33.toInt(),
            0xFF8D6E63.toInt(),
            0xFF757575.toInt(),
            0xFF607D8B.toInt(),
            0xFF000000.toInt()
        )
        folderIcons = intArrayOf(
            AppR.drawable.baseline_folder_00_24,
            AppR.drawable.baseline_folder_01_24,
            AppR.drawable.baseline_folder_02_24,
            AppR.drawable.baseline_folder_03_24,
            AppR.drawable.baseline_folder_04_24,
            AppR.drawable.baseline_folder_05_24,
            AppR.drawable.baseline_folder_06_24,
            AppR.drawable.baseline_folder_07_24,
            AppR.drawable.baseline_folder_08_24,
            AppR.drawable.baseline_folder_09_24,
            AppR.drawable.baseline_folder_10_24,
            AppR.drawable.baseline_folder_11_24,
            AppR.drawable.baseline_folder_12_24,
            AppR.drawable.baseline_folder_13_24,
            AppR.drawable.baseline_folder_14_24,
            AppR.drawable.baseline_folder_black_24
        )
        searchIcons = intArrayOf(
            AppR.drawable.baseline_search_00_24,
            AppR.drawable.baseline_search_01_24,
            AppR.drawable.baseline_search_02_24,
            AppR.drawable.baseline_search_03_24,
            AppR.drawable.baseline_search_04_24,
            AppR.drawable.baseline_search_05_24,
            AppR.drawable.baseline_search_06_24,
            AppR.drawable.baseline_search_07_24,
            AppR.drawable.baseline_search_08_24,
            AppR.drawable.baseline_search_09_24,
            AppR.drawable.baseline_search_10_24,
            AppR.drawable.baseline_search_11_24,
            AppR.drawable.baseline_search_12_24,
            AppR.drawable.baseline_search_13_24,
            AppR.drawable.baseline_search_14_24,
            AppR.drawable.baseline_search_15_24
        )
        viewModeNames = intArrayOf(
            AppR.string.page_effect,
            AppR.string.page_scroll,
            AppR.string.list_hori,
            AppR.string.list_vert
        )
        imageSizeNames = intArrayOf(AppR.string.best_size, AppR.string.reduce_image)
        imageSizeInfos = intArrayOf(AppR.string.best_info, AppR.string.reduce_info)
        downFilterValues = intArrayOf(0, 8, 4, 5, 6, 7, FileType.ALBUM, FileType.ARCHIVE, 43)
        downFilterNames = intArrayOf(AppR.string.all, AppR.string.page, AppR.string.image, AppR.string.video, AppR.string.audio, AppR.string.doc, AppR.string.album, AppR.string.zip, AppR.string.others)
    }
}
