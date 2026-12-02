package ch.opumlabs.opumbrowser.script

open class ScriptCriteria(
    name: String?,
    namespace: String?,
    var excludes: Array<String?>?,
    var includes: Array<String?>?,
    var matches: Array<String?>?
) : ScriptId(name, namespace)
