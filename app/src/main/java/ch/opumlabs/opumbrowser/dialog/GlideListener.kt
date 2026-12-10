package ch.opumlabs.opumbrowser.dialog

import com.bumptech.glide.load.DataSource
import com.bumptech.glide.load.engine.GlideException
import com.bumptech.glide.request.RequestListener
import com.bumptech.glide.request.target.Target

/**
 * A Glide listener for the picture dialogs from two plain functions: [failed] (returns whether it took care of the
 * failure) and [ready] (gets the picture; returns whether it put it in place itself). Replaces the same two-method
 * objects written out in three dialogs (2026-12-10).
 */
internal fun glideListener(failed: () -> Boolean, ready: (Any?) -> Boolean): RequestListener<Any?> = object : RequestListener<Any?> {
    override fun onLoadFailed(glideException: GlideException?, model: Any?, target: Target<Any?>, isFirstResource: Boolean): Boolean = failed()

    override fun onResourceReady(resource: Any?, model: Any, target: Target<Any?>?, dataSource: DataSource, isFirstResource: Boolean): Boolean =
        ready(resource)
}
