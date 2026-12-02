package ch.opumlabs.opumbrowser.view

interface MyFadeListener {
    fun onFadeEnd(shown: Boolean)

    fun onFadeStart(shown: Boolean, animate: Boolean)
}
