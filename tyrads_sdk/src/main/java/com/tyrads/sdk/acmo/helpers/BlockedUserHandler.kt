package com.tyrads.sdk.acmo.helpers

import AcmoInitModel
import AcmoKeyNames
import AccountInfo
import AppInfo
import Data
import TyradsActivity
import android.util.Base64
import android.util.Log
import com.tyrads.sdk.Tyrads
import org.json.JSONObject
import java.nio.charset.Charset

object BlockedUserHandler {

    fun handle(responseBody: String?, userID: String?): Boolean {
        return try {
            val dataMap = if (!responseBody.isNullOrBlank()) {
                try { JSONObject(responseBody) } catch (e: Exception) { JSONObject() }
            } else {
                JSONObject()
            }

            val payload = if (dataMap.has("data") && !dataMap.isNull("data")) {
                dataMap.getJSONObject("data")
            } else {
                JSONObject()
            }

            val rawToken = if (payload.has("token")) payload.getString("token") else ""

            if (rawToken.isNotEmpty()) {
                val sdk = Tyrads.getInstance()
                sdk.isBlocked = true
                sdk.token = rawToken
                sdk.safePreferences?.edit()
                    ?.putString(AcmoKeyNames.USER_ID, sdk.token)
                    ?.apply()

                val resolvedUserID = if (!userID.isNullOrEmpty()) {
                    userID
                } else {
                    sdk.safePreferences?.getString(AcmoKeyNames.USER_ID, "") ?: ""
                }
                sdk.publisherUserID = resolvedUserID
                if (resolvedUserID.isNotEmpty()) {
                    sdk.safePreferences?.edit()
                        ?.putString(AcmoKeyNames.USER_ID, resolvedUserID)
                        ?.apply()
                }

                sdk.newUser = false
                val colors = extractColorsFromToken(sdk.token)

                sdk.loginData = AcmoInitModel(
                    data = Data(
                        token = sdk.token,
                        accountInfo = AccountInfo(id = 0, publisherUserId = resolvedUserID),
                        appInfo = AppInfo(
                            headerColor = colors["headerColor"] ?: "",
                            mainColor = colors["mainColor"] ?: "",
                            premiumColor = colors["premiumColor"] ?: ""
                        )
                    )
                )

                sdk.track(TyradsActivity.INITIALIZED)
                sdk._isLoggedIn.value = true
                Tyrads.getInstance().log("BlockedUserHandler: login successful for blocked user")
                true
            } else {
                false
            }
        } catch (e: Exception) {
            Tyrads.getInstance().log("BlockedUserHandler: error handling blocked user: ${e.message}", Log.ERROR)
            false
        }
    }

    private fun extractColorsFromToken(jwtToken: String): Map<String, String> {
        val sdk = Tyrads.getInstance()
        var headerColor = "#000F1E"
        var mainColor = "#2CB388"
        var premiumColor = "#02B5BE"

        try {
            val parts = jwtToken.split(".")
            if (parts.size >= 2) {
                val normalizedPart = base64UrlNormalize(parts[1])
                val payloadBytes = Base64.decode(normalizedPart, Base64.DEFAULT)
                val payloadString = String(payloadBytes, Charset.forName("UTF-8"))
                val decoded = JSONObject(payloadString)

                val publisherApp = decoded
                    .optJSONObject("data")
                    ?.optJSONObject("publisherApp")

                if (publisherApp != null) {
                    if (publisherApp.has("mainColor") && !publisherApp.isNull("mainColor")) {
                        mainColor = publisherApp.getString("mainColor")
                    }
                    if (publisherApp.has("headerColor") && !publisherApp.isNull("headerColor")) {
                        headerColor = publisherApp.getString("headerColor")
                    }
                    if (publisherApp.has("premiumColor") && !publisherApp.isNull("premiumColor")) {
                        premiumColor = publisherApp.getString("premiumColor")
                    }
                }
            }
        } catch (e: Exception) {
            Tyrads.getInstance().log("BlockedUserHandler: failed to extract colors from token: ${e.message}", Log.ERROR)
        }

        sdk.headerColor = headerColor
        sdk.mainColor = mainColor
        sdk.premiumColor = premiumColor

        return mapOf(
            "headerColor" to headerColor,
            "mainColor" to mainColor,
            "premiumColor" to premiumColor
        )
    }

    private fun base64UrlNormalize(input: String): String {
        val padded = when (input.length % 4) {
            2 -> "$input=="
            3 -> "$input="
            else -> input
        }
        return padded.replace('-', '+').replace('_', '/')
    }
}
