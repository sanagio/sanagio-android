package com.sanagio.app

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast

/**
 * The Photo button of the Quick log widget: the camera at once, with
 * nothing of the app in between. It has no screen of its own (a see-through
 * window); the photo taken is handed to the app as a photo shared with it,
 * which sends it to the diary and shows where it went. A camera closed
 * without a photo leaves the home screen as it was.
 */
class SnapActivity : Activity() {
    private var photo: Uri? = null

    override fun onCreate(saved: Bundle?) {
        super.onCreate(saved)
        if (saved != null) {
            // Made again while the camera is out: its photo still comes here.
            photo = saved.getString("photo")?.let(Uri::parse)
            return
        }
        if (Store.server(this).isEmpty()) {
            startActivity(Intent(this, MainActivity::class.java))
            finish()
            return
        }
        val to = CaptureProvider.newPhoto(this)
        photo = to
        try {
            @Suppress("DEPRECATION")
            startActivityForResult(CaptureProvider.camera(to), REQ_SNAP)
        } catch (e: Exception) {
            Toast.makeText(this, R.string.no_camera, Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        photo?.let { out.putString("photo", it.toString()) }
    }

    @Deprecated("The platform's own way to get an activity's result, without a library")
    override fun onActivityResult(code: Int, result: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(code, result, data)
        val taken = photo
        if (code == REQ_SNAP && result == RESULT_OK && taken != null && CaptureProvider.written(this, taken)) {
            startActivity(
                Intent(this, MainActivity::class.java)
                    .setAction(Intent.ACTION_SEND)
                    .setType("image/jpeg")
                    .putExtra(Intent.EXTRA_STREAM, taken)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
            )
        }
        finish()
    }

    private companion object {
        const val REQ_SNAP = 1
    }
}
