package com.zaid.studysync.ui.common

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.LayoutInflater
import android.view.Window
import android.widget.TextView
import com.zaid.studysync.R

class LoadingDialog(private val context: Context) {

    private var dialog: Dialog? = null

    fun show(message: String = "Please wait...") {
        if (dialog?.isShowing == true) {
            dialog?.findViewById<TextView>(R.id.tvLoadingMessage)?.text = message
            return
        }

        val view = LayoutInflater.from(context).inflate(R.layout.dialog_loading, null, false)
        view.findViewById<TextView>(R.id.tvLoadingMessage).text = message

        dialog = Dialog(context).apply {
            requestWindowFeature(Window.FEATURE_NO_TITLE)
            setContentView(view)
            setCancelable(false)
            window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            show()
        }
    }

    fun dismiss() {
        try {
            if (dialog?.isShowing == true) {
                dialog?.dismiss()
            }
        } catch (_: IllegalArgumentException) {
            // Window already detached
        } finally {
            dialog = null
        }
    }
}
