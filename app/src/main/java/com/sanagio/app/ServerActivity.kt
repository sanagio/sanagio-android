package com.sanagio.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import java.net.HttpURLConnection
import java.net.URL

/**
 * Where the diary lives: the first screen of a build that has no server of
 * its own (a test build; a release build shows sanagio.com and never comes
 * here), and the one "Change server" opens. The address is tried before it
 * is kept; one that does not answer can still be kept by asking twice, for
 * a server that is down right now.
 */
class ServerActivity : Activity() {
    private var failed = ""

    override fun onCreate(saved: Bundle?) {
        super.onCreate(saved)
        if (!Store.serverChoice) {
            finish()
            return
        }
        setContentView(R.layout.activity_server)
        val field = findViewById<EditText>(R.id.address)
        val go = findViewById<Button>(R.id.go)
        val note = findViewById<TextView>(R.id.note)
        // Which app this is: its version, its build and the commit it was built from.
        findViewById<TextView>(R.id.version).text = if (BuildConfig.COMMIT.isEmpty()) {
            getString(R.string.version_line, getString(R.string.app_name), BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE)
        } else {
            getString(R.string.version_line_commit, getString(R.string.app_name), BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE, BuildConfig.COMMIT)
        }
        field.setText(Store.server(this).ifEmpty { "https://" })
        field.setSelection(field.text.length)
        val submit = {
            val origin = Address.normalise(field.text.toString())
            when {
                origin == null -> show(note, getString(R.string.server_not_an_address))
                origin == failed -> keep(origin)
                else -> {
                    go.isEnabled = false
                    show(note, getString(R.string.server_trying))
                    Thread {
                        val ok = answers(origin)
                        runOnUiThread {
                            go.isEnabled = true
                            if (ok) {
                                keep(origin)
                            } else {
                                failed = origin
                                show(note, getString(R.string.server_no_answer, origin))
                            }
                        }
                    }.start()
                }
            }
        }
        go.setOnClickListener { submit() }
        field.setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_GO || action == EditorInfo.IME_ACTION_DONE) {
                submit()
                true
            } else {
                false
            }
        }
    }

    private fun show(note: TextView, text: String) {
        note.text = text
        note.visibility = View.VISIBLE
    }

    /** Whether a diary answers at the address (its health check). */
    private fun answers(origin: String): Boolean {
        var conn: HttpURLConnection? = null
        return try {
            conn = URL("$origin/healthz").openConnection() as HttpURLConnection
            conn.connectTimeout = 8_000
            conn.readTimeout = 8_000
            conn.responseCode == 200
        } catch (e: Exception) {
            false
        } finally {
            conn?.disconnect()
        }
    }

    private fun keep(origin: String) {
        Store.setServer(this, origin)
        Widgets.update(applicationContext)
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        finish()
    }
}
