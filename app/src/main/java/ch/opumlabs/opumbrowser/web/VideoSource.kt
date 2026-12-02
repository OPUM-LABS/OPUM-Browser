package ch.opumlabs.opumbrowser.web

/** Where a full-screen video comes from; it decides the player (video or image viewer) and its controls. */
enum class VideoSource {
    /** Any other page. */
    PAGE,

    /** A page without a host, such as a local file. */
    LOCAL,
    YOUTUBE,

    /** A YouTube player the page script found on another site. */
    YOUTUBE_EMBED,
    INSTAGRAM,

    /** Comic and game sites, shown in the image viewer. */
    IMAGE_SITE,

    /** A video opened from the reader. */
    READER,
}
