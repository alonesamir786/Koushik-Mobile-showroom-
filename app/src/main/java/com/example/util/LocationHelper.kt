package com.example.util

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import com.example.core.AppResult
import com.example.core.LocationSnapshot
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.coroutines.resume

object LocationHelper {

  @SuppressLint("MissingPermission")
  suspend fun fetchCurrentLocation(context: Context): AppResult<LocationSnapshot> {
    val fusedClient = LocationServices.getFusedLocationProviderClient(context)
    val cts = CancellationTokenSource()
    val location: Location? = suspendCancellableCoroutine { cont ->
      cont.invokeOnCancellation { cts.cancel() }
      runCatching {
        fusedClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token)
          .addOnSuccessListener { loc ->
            if (loc != null) {
              cont.resume(loc)
            } else {
              fusedClient.lastLocation
                .addOnSuccessListener { last -> cont.resume(last ?: fallbackLastKnown(context)) }
                .addOnFailureListener { cont.resume(fallbackLastKnown(context)) }
            }
          }
          .addOnFailureListener {
            cont.resume(fallbackLastKnown(context))
          }
      }.onFailure {
        cont.resume(fallbackLastKnown(context))
      }
    }

    if (location == null) {
      return AppResult.Error(
        "GPS fix unavailable. Ensure Location Services are enabled and try again."
      )
    }

    val address = reverseGeocode(context, location.latitude, location.longitude)
    return AppResult.Success(
      LocationSnapshot(
        latitude = location.latitude,
        longitude = location.longitude,
        accuracyMeters = location.accuracy.toDouble(),
        address = address
      )
    )
  }

  @SuppressLint("MissingPermission")
  private fun fallbackLastKnown(context: Context): Location? {
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
    val providers = listOf(
      LocationManager.GPS_PROVIDER,
      LocationManager.NETWORK_PROVIDER,
      LocationManager.PASSIVE_PROVIDER
    )
    var best: Location? = null
    for (p in providers) {
      val loc = runCatching { lm.getLastKnownLocation(p) }.getOrNull() ?: continue
      if (best == null || loc.accuracy < best.accuracy) best = loc
    }
    return best
  }

  @Suppress("DEPRECATION")
  private suspend fun reverseGeocode(
    context: Context,
    lat: Double,
    lng: Double
  ): String = withContext(Dispatchers.IO) {
    if (!Geocoder.isPresent()) {
      return@withContext "%.5f, %.5f".format(Locale.US, lat, lng)
    }
    runCatching {
      val geocoder = Geocoder(context, Locale.getDefault())
      val addresses = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        suspendCancellableCoroutine { cont ->
          geocoder.getFromLocation(lat, lng, 1) { list ->
            cont.resume(list)
          }
        }
      } else {
        geocoder.getFromLocation(lat, lng, 1)
      }
      val first = addresses?.firstOrNull()
      if (first != null) {
        listOfNotNull(
          first.subLocality,
          first.locality,
          first.subAdminArea,
          first.adminArea,
          first.countryName
        ).distinct().joinToString(", ").ifBlank {
          first.getAddressLine(0) ?: "%.5f, %.5f".format(Locale.US, lat, lng)
        }
      } else {
        "%.5f, %.5f".format(Locale.US, lat, lng)
      }
    }.getOrElse { "%.5f, %.5f".format(Locale.US, lat, lng) }
  }

  fun openInMaps(context: Context, lat: Double, lng: Double, label: String) {
    val encodedLabel = Uri.encode(label)
    val geoUri = Uri.parse("geo:$lat,$lng?q=$lat,$lng($encodedLabel)")
    val geoIntent = Intent(Intent.ACTION_VIEW, geoUri)
    val launched = runCatching {
      if (geoIntent.resolveActivity(context.packageManager) != null) {
        context.startActivity(geoIntent)
        true
      } else false
    }.getOrDefault(false)

    if (!launched) {
      val webUri = Uri.parse("https://maps.google.com/?q=$lat,$lng")
      runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, webUri))
      }
    }
  }
}
