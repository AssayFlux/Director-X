package com.directorx.editor.ui.editor

import com.directorx.editor.engine.MediaRelinkProbe

/**
 * Keeps only relink results that still describe the media currently referenced
 * by the document. Clip IDs can be replaced by split/duplicate operations and
 * a relink can keep an ID while changing its URI.
 */
internal fun reconcileMediaRelinkReports(
    currentMediaSources: Map<String, String>,
    reports: Map<String, MediaRelinkProbe.ClipRelinkReport>,
): Map<String, MediaRelinkProbe.ClipRelinkReport> = reports.filter { (id, report) ->
    currentMediaSources[id] == report.sourceUri
}
