package com.liquidsystem.xposed

import android.view.View
import android.view.ViewGroup

/**
 * A short outline of the views around the Now Bar, for "Copy report". Samsung's layout cannot be
 * read from outside the phone. It records class names, ids and sizes, never text or pictures.
 */
internal fun describeLayout(containers: List<View>, limit: Int, maxDepth: Int = 7): String {
    val out = StringBuilder()
    for (container in containers) {
        if (out.length >= limit) break
        out.append("inside: ")
        out.append(generateSequence(container.parent as? View) { it.parent as? View }.joinToString(" < ") { brief(it) })
        out.append('\n')
        outline(container, 0, out, limit, maxDepth)
    }
    return if (out.length <= limit) out.toString() else out.substring(0, limit) + "…cut"
}

private fun outline(view: View, depth: Int, out: StringBuilder, limit: Int, maxDepth: Int) {
    if (out.length >= limit) return
    repeat(depth) { out.append(' ') }
    out.append(brief(view)).append('\n')
    if (view is ViewGroup && view.visibility != View.GONE && depth < maxDepth) {
        for (i in 0 until view.childCount) outline(view.getChildAt(i), depth + 1, out, limit, maxDepth)
    }
}

private fun brief(view: View): String = buildString {
    append(view.javaClass.name.substringAfterLast('.'))
    if (view.id != View.NO_ID) {
        runCatching { view.resources.getResourceEntryName(view.id) }.getOrNull()?.let { append('#').append(it) }
    }
    append(' ').append(view.width).append('x').append(view.height)
    append('@').append(view.left).append(',').append(view.top)
    if (view.visibility == View.GONE) append(" gone") else if (view.visibility == View.INVISIBLE) append(" invisible")
    if (view.alpha < 1f) append(" a=").append((view.alpha * 100).toInt())
    view.background?.let { append(" bg=").append(it.javaClass.name.substringAfterLast('.')) }
}
