package com.example.live

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import android.util.Log

class ToolExecutionEngine(private val context: Context) {
    
    fun openApp(packageName: String): Boolean {
        return try {
            val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
            if (launchIntent != null) {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launchIntent)
                true
            } else {
                Log.e("ToolExecution", "App not found: $packageName")
                false
            }
        } catch (e: Exception) {
            Log.e("ToolExecution", "Error opening app", e)
            false
        }
    }

    fun searchAndCallContact(contactName: String): Boolean {
        return try {
            val phoneNumber = getContactPhoneNumber(contactName)
            if (phoneNumber != null) {
                val intent = Intent(Intent.ACTION_CALL)
                intent.data = Uri.parse("tel:$phoneNumber")
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                true
            } else {
                Log.e("ToolExecution", "Contact not found: $contactName")
                false
            }
        } catch (e: Exception) {
            Log.e("ToolExecution", "Error calling contact", e)
            false
        }
    }

    fun sendWhatsAppMessage(contactName: String, message: String): Boolean {
        return try {
            val phoneNumber = getContactPhoneNumber(contactName)
            if (phoneNumber != null) {
                // Ensure number is in international format (roughly) or let WhatsApp handle it
                val uri = Uri.parse("https://api.whatsapp.com/send?phone=$phoneNumber&text=${Uri.encode(message)}")
                val intent = Intent(Intent.ACTION_VIEW, uri)
                intent.setPackage("com.whatsapp")
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (intent.resolveActivity(context.packageManager) != null) {
                    context.startActivity(intent)
                    true
                } else {
                    false
                }
            } else {
                false
            }
        } catch (e: Exception) {
            Log.e("ToolExecution", "Error sending WhatsApp", e)
            false
        }
    }

    fun sendGmail(recipientEmail: String, subject: String, body: String): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_SENDTO).apply {
                data = Uri.parse("mailto:")
                putExtra(Intent.EXTRA_EMAIL, arrayOf(recipientEmail))
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_TEXT, body)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            Log.e("ToolExecution", "Error sending Gmail", e)
            false
        }
    }

    private fun getContactPhoneNumber(name: String): String? {
        val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        val projection = arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER)
        val selection = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?"
        val selectionArgs = arrayOf("%$name%")
        
        context.contentResolver.query(uri, projection, selection, selectionArgs, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val numberIndex = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                if (numberIndex >= 0) {
                    return cursor.getString(numberIndex).replace(Regex("[^0-9+]"), "")
                }
            }
        }
        return null
    }
}
