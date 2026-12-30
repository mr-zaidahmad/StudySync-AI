package com.zaid.studysync.ui.common

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.LayoutInflater
import android.view.ViewGroup
import android.view.Window
import android.widget.ImageView
import android.widget.TextView
import androidx.annotation.DrawableRes
import com.google.android.material.button.MaterialButton
import com.zaid.studysync.R
import com.zaid.studysync.utils.PermissionHelper

object PermissionExplainerDialog {

    fun showMicrophoneExplainer(
        context: Context,
        onConfirm: () -> Unit,
        onCancel: (() -> Unit)? = null
    ) {
        showDialog(
            context = context,
            iconResId = R.drawable.ic_mic,
            title = "Microphone Access Needed",
            message = "StudySync AI needs microphone access so you can discuss the lecture live with your study group.",
            positiveText = "Allow Mic",
            negativeText = "Not Now",
            onPositive = onConfirm,
            onNegative = onCancel
        )
    }

    fun showMicrophoneDeniedDialog(
        context: Context,
        isPermanentlyDenied: Boolean,
        onRetryPermission: (() -> Unit)? = null,
        onDismiss: (() -> Unit)? = null
    ) {
        if (isPermanentlyDenied) {
            showDialog(
                context = context,
                iconResId = R.drawable.ic_mic_off,
                title = "Microphone Disabled",
                message = "Microphone access is blocked for StudySync AI. Open App Settings and allow Microphone permission to join group voice calls.",
                positiveText = "Open Settings",
                negativeText = "Cancel",
                onPositive = { PermissionHelper.openAppSettings(context) },
                onNegative = onDismiss
            )
        } else {
            showDialog(
                context = context,
                iconResId = R.drawable.ic_mic_off,
                title = "Microphone Permission Denied",
                message = "You can still watch the synchronized lecture and chat by text, or allow Microphone permission to join the voice call.",
                positiveText = "Try Again",
                negativeText = "Close",
                onPositive = { onRetryPermission?.invoke() },
                onNegative = onDismiss
            )
        }
    }

    private fun showDialog(
        context: Context,
        @DrawableRes iconResId: Int,
        title: String,
        message: String,
        positiveText: String,
        negativeText: String,
        onPositive: () -> Unit,
        onNegative: (() -> Unit)? = null
    ) {
        val view = LayoutInflater.from(context)
            .inflate(R.layout.dialog_permission_explainer, null, false)

        val ivIcon = view.findViewById<ImageView>(R.id.ivPermissionIcon)
        val tvTitle = view.findViewById<TextView>(R.id.tvPermissionTitle)
        val tvMessage = view.findViewById<TextView>(R.id.tvPermissionMessage)
        val btnNegative = view.findViewById<MaterialButton>(R.id.btnPermissionNegative)
        val btnPositive = view.findViewById<MaterialButton>(R.id.btnPermissionPositive)

        ivIcon.setImageResource(iconResId)
        tvTitle.text = title
        tvMessage.text = message
        btnPositive.text = positiveText
        btnNegative.text = negativeText

        val dialog = Dialog(context).apply {
            requestWindowFeature(Window.FEATURE_NO_TITLE)
            setContentView(view)
            setCancelable(true)
            setOnCancelListener { onNegative?.invoke() }
            window?.apply {
                setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
                val width = (context.resources.displayMetrics.widthPixels * 0.90).toInt()
                setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT)
            }
        }

        btnNegative.setOnClickListener {
            dialog.dismiss()
            onNegative?.invoke()
        }

        btnPositive.setOnClickListener {
            dialog.dismiss()
            onPositive()
        }

        try {
            dialog.show()
        } catch (_: Exception) {
            // Host window closed before dialog could be presented
        }
    }
}
