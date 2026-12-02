package ch.opumlabs.opumbrowser.script

open class ScriptMetadata(
    name: String?,
    namespace: String?,
    excludes: Array<String?>?,
    includes: Array<String?>?,
    matches: Array<String?>?
) : ScriptCriteria(name, namespace, excludes, includes, matches) {
    var description: String? = null
    var downloadUrl: String? = null
    var updateUrl: String? = null
    var installUrl: String? = null
    var iconText: String? = null
    var runAt: String? = null
    var flags: Int = 0
    var version: String? = null
    var requires: Array<ScriptRequire?>? = null
    var resourceList: Array<ScriptResource?>? = null
}
