package com.music.bitchord.desktop

import java.awt.Desktop
import java.net.URI

object DesktopExternalLinks {
    /** Puts [text] on the system clipboard. */
    fun copy(text: String): Result<Unit> = runCatching {
        java.awt.Toolkit.getDefaultToolkit().systemClipboard
            .setContents(java.awt.datatransfer.StringSelection(text), null)
    }

    fun open(uri: String): Result<Unit> = runCatching {
        check(Desktop.isDesktopSupported()) { "This desktop environment cannot open links" }
        Desktop.getDesktop().browse(URI(uri))
    }

    /** Opens a downloaded file with the application the OS associates with it. */
    fun openFile(file: java.io.File): Result<Unit> = runCatching {
        check(Desktop.isDesktopSupported()) { "This desktop environment cannot open files" }
        Desktop.getDesktop().open(file)
    }

    /** Shows [file] in the file manager, falling back to its folder when the platform cannot select it. */
    fun reveal(file: java.io.File): Result<Unit> = runCatching {
        check(Desktop.isDesktopSupported()) { "This desktop environment cannot open folders" }
        val desktop = Desktop.getDesktop()
        val selected = desktop.isSupported(Desktop.Action.BROWSE_FILE_DIR) &&
            runCatching { desktop.browseFileDirectory(file) }.isSuccess
        if (!selected) desktop.open(file.parentFile)
    }
}
