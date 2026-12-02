package ch.opumlabs.opumbrowser.subtitle

/**
 * One entry of a cue list: from [start] (ms) on, show [text]; a null [text] clears the subtitle.
 */
class SubtitleItem(
    var start: Long,
    var text: String?,
)
