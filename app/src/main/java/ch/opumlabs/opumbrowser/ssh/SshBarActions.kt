package ch.opumlabs.opumbrowser.ssh

/**
 * What the browser's bar buttons do in SSH mode (2026-12-06): the SSH screen shows the browser's own bars, with the
 * same buttons in the same places (Settings › Layout), so muscle memory works. A button whose action has a meaning for
 * SSH runs it ([of]); every other one stays where it is, dimmed ([dimmed]), and does nothing. Button swipes and long
 * presses go through the same mapping.
 */
object SshBarActions {
    enum class Action {
        /** The address pill (and its long press): the quick-connect field on the start screen. */
        QUICK,
        MENU,
        /** New tab, home: the start screen. */
        START,
        OVERVIEW,
        RECONNECT,
        CLOSE,
        CLOSE_ALL,
        CLOSE_OTHERS,
        /** Back and forward: through the places visited (sessions, start screen), never closing a session. */
        BACK,
        FORWARD,
        PREVIOUS,
        NEXT,
        COPY_ADDRESS,
        /** Split screen (84): two sessions at once. */
        SPLIT,
        SCROLL_TOP,
        SCROLL_BOTTOM,
        PAGE_UP,
        PAGE_DOWN,
        FONT_SIZE,
        WORKSPACES,
        /** The SSH action (83): back to the browser. */
        WEB,
        SETTINGS,
        EXIT,
    }

    /** The SSH meaning of bar action [id] (see `MainConst.mainMenuNames`), or null when it has none. */
    fun of(id: Int): Action? = when (id) {
        // 1 address bar, 51 its long press (address menu), 1001 the pill's icon
        1, 51, 1001 -> Action.QUICK
        2 -> Action.MENU
        5, 28 -> Action.START
        30, 70 -> Action.OVERVIEW
        35 -> Action.RECONNECT
        38 -> Action.CLOSE
        39 -> Action.CLOSE_ALL
        59 -> Action.CLOSE_OTHERS
        26 -> Action.BACK
        27 -> Action.FORWARD
        36 -> Action.PREVIOUS
        37 -> Action.NEXT
        43 -> Action.COPY_ADDRESS
        84 -> Action.SPLIT
        55 -> Action.SCROLL_TOP
        56 -> Action.SCROLL_BOTTOM
        57 -> Action.PAGE_UP
        58 -> Action.PAGE_DOWN
        19, 47 -> Action.FONT_SIZE
        74 -> Action.WORKSPACES
        83 -> Action.WEB
        65 -> Action.SETTINGS
        25 -> Action.EXIT
        else -> null
    }

    /** A button that stays in its place but is dimmed and does nothing in SSH mode. */
    fun dimmed(id: Int): Boolean = id > 0 && of(id) == null

    /**
     * Whether a button swipe to [action] runs in SSH mode (2026-12-06): it follows its own action, not the button's — a
     * swipe that means something works also on a dimmed button; one that doesn't is left out (no mark, no TalkBack
     * action, no trail), and so are Back and Forward while there is nowhere to go.
     */
    fun swipeAllowed(action: Int, canBack: Boolean, canForward: Boolean): Boolean =
        of(action) != null && !dimmed(action, canBack, canForward)

    /** As [dimmed], and Back or Forward while there is nowhere to go ([canBack], [canForward]), as in the browser. */
    fun dimmed(id: Int, canBack: Boolean, canForward: Boolean): Boolean = when (of(id)) {
        Action.BACK -> !canBack
        Action.FORWARD -> !canForward
        else -> dimmed(id)
    }
}
