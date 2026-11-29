package com.alex.remihub.adventures

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import java.net.URLEncoder

internal fun campgroundAddress(campground: Campground?): String? {
    val saved = campground ?: return null
    val street = saved.address?.trim()?.takeIf(String::isNotEmpty) ?: return null
    return listOfNotNull(street, saved.city, saved.stateProvince,
        saved.postalCode, saved.country)
        .map(String::trim).filter(String::isNotEmpty).joinToString(", ")
}

internal fun mapsUri(address: String, navigation: Boolean, browser: Boolean): String {
    val destination = URLEncoder.encode(address, "UTF-8")
    return when {
        browser && navigation -> "https://www.google.com/maps/dir/?api=1&destination=$destination&travelmode=driving"
        browser -> "https://www.google.com/maps/search/?api=1&query=$destination"
        navigation -> "google.navigation:q=$destination&mode=d"
        else -> "geo:0,0?q=$destination"
    }
}

internal fun openCampgroundMap(context: Context, address: String, navigation: Boolean) {
    val maps = Intent(Intent.ACTION_VIEW, Uri.parse(mapsUri(address, navigation, browser = false)))
        .setPackage("com.google.android.apps.maps")
    try {
        context.startActivity(maps)
    } catch (_: ActivityNotFoundException) {
        openCampgroundMapInBrowser(context, address, navigation)
    } catch (_: SecurityException) {
        openCampgroundMapInBrowser(context, address, navigation)
    }
}

private fun openCampgroundMapInBrowser(context: Context, address: String, navigation: Boolean) {
    val browser = Intent(Intent.ACTION_VIEW, Uri.parse(mapsUri(address, navigation, browser = true)))
        .addCategory(Intent.CATEGORY_BROWSABLE)
    try {
        context.startActivity(browser)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "No map or browser app is available", Toast.LENGTH_SHORT).show()
    } catch (_: SecurityException) {
        Toast.makeText(context, "No map or browser app is available", Toast.LENGTH_SHORT).show()
    }
}
