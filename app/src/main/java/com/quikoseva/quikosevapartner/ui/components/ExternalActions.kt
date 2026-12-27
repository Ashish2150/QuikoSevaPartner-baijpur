package com.quikoseva.quikosevapartner.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log

/** Hands work to other apps (dialer, maps). Every call reports failure instead of crashing when no app can respond. */
object ExternalActions {
    private const val TAG = "ExternalActions"

    /** Opens the dialer with [phone] filled in; no call permission is needed because the user presses call. */
    fun dial(context: Context, phone: String): Boolean {
        val number = phone.filter { it.isDigit() || it == '+' }
        if (number.isEmpty()) return false
        return start(context, Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")))
    }

    fun openMap(context: Context, address: String): Boolean {
        if (address.isBlank()) return false
        return start(context, Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=${Uri.encode(address)}")))
    }

    private fun start(context: Context, intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: ActivityNotFoundException) {
        Log.w(TAG, "No app can handle ${intent.action}", e)
        false
    } catch (e: SecurityException) {
        Log.w(TAG, "Not allowed to start ${intent.action}", e)
        false
    }
}
