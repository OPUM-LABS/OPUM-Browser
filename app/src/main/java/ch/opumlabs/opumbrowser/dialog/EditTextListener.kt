package ch.opumlabs.opumbrowser.dialog

/** The text a text-entry sheet hands back ([onText]), or that it was cleared ([onCleared]). */
interface EditTextListener {
    fun onText(input: String?)
    fun onCleared()
}
