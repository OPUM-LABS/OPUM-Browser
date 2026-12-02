package ch.opumlabs.opumbrowser.dialog

/** A yes / no result handed back by a dialog or a background job (a choice made, a job finished or not). */
interface ResultListener {
    fun onChanged(deskMode: Boolean)
}
