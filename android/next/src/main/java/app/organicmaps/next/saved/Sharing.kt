package app.organicmaps.next.saved

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.content.FileProvider
import app.organicmaps.next.R
import app.organicmaps.sdk.bookmarks.data.BookmarkManager
import app.organicmaps.sdk.bookmarks.data.BookmarkSharingResult
import app.organicmaps.sdk.bookmarks.data.FileType
import java.io.File

/** Exports a list to a KMZ or GPX file and hands it to the system share sheet. */
object Sharing : BookmarkManager.BookmarksSharingListener {
    private var context: Context? = null

    fun shareList(context: Context, listId: Long, type: FileType) {
        if (this.context == null) BookmarkManager.INSTANCE.addSharingListener(this)
        this.context = context.applicationContext
        Toast.makeText(context, R.string.share_preparing, Toast.LENGTH_SHORT).show()
        BookmarkManager.INSTANCE.prepareCategoriesForSharing(longArrayOf(listId), type)
    }

    override fun onPreparedFileForSharing(result: BookmarkSharingResult) {
        val context = context ?: return
        when (result.code) {
            BookmarkSharingResult.SUCCESS -> send(context, File(result.sharingPath), result.mimeType)
            BookmarkSharingResult.EMPTY_CATEGORY ->
                Toast.makeText(context, R.string.share_empty, Toast.LENGTH_SHORT).show()
            else -> Toast.makeText(context, R.string.share_failed, Toast.LENGTH_SHORT).show()
        }
    }

    private fun send(context: Context, file: File, mimeType: String) {
        val uri = FileProvider.getUriForFile(context, context.packageName + ".provider", file)
        val send =
            Intent(Intent.ACTION_SEND)
                .setType(mimeType)
                .putExtra(Intent.EXTRA_STREAM, uri)
                .putExtra(Intent.EXTRA_SUBJECT, file.nameWithoutExtension)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        // The chooser does not copy EXTRA_STREAM into ClipData, which carries the read grant.
        send.clipData = ClipData.newRawUri(file.name, uri)
        val chooser = Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }
}
