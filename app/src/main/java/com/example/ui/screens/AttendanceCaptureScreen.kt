package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.example.core.AppResult
import com.example.core.DateUtils
import com.example.core.LocalAppStrings
import com.example.core.LocationSnapshot
import com.example.ui.components.CenteredFormContainer
import com.example.ui.components.ShowroomLogoBanner
import com.example.ui.theme.AbsentRed
import com.example.ui.theme.PresentGreen
import com.example.util.LocationHelper
import com.example.util.PhotoStorageHelper
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

@Composable
fun AttendanceCaptureScreen(
  userId: String,
  isCheckOut: Boolean,
  isBusy: Boolean,
  onCancel: () -> Unit,
  onConfirm: (photoPath: String?, location: LocationSnapshot) -> Unit
) {
  BackHandler(onBack = onCancel)
  val strings = LocalAppStrings.current
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val scope = rememberCoroutineScope()

  var hasCameraPermission by remember {
    mutableStateOf(
      ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED
    )
  }
  var hasLocationPermission by remember {
    mutableStateOf(
      ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED
    )
  }

  var capturedPhotoPath by remember { mutableStateOf<String?>(null) }
  var isCapturing by remember { mutableStateOf(false) }
  var captureError by remember { mutableStateOf<String?>(null) }

  var locationState by remember { mutableStateOf<LocationSnapshot?>(null) }
  var locationLoading by remember { mutableStateOf(false) }
  var locationError by remember { mutableStateOf<String?>(null) }

  val imageCapture = remember {
    ImageCapture.Builder()
      .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
      .build()
  }

  fun fetchGps() {
    if (!hasLocationPermission) return
    scope.launch {
      locationLoading = true
      locationError = null
      when (val res = LocationHelper.fetchCurrentLocation(context)) {
        is AppResult.Success -> locationState = res.data
        is AppResult.Error -> locationError = res.message
      }
      locationLoading = false
    }
  }

  val permissionsLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestMultiplePermissions()
  ) { results ->
    hasCameraPermission = results[Manifest.permission.CAMERA] == true || hasCameraPermission
    hasLocationPermission =
      results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
        results[Manifest.permission.ACCESS_COARSE_LOCATION] == true ||
        hasLocationPermission
    if (hasLocationPermission) fetchGps()
  }

  LaunchedEffect(Unit) {
    val missing = mutableListOf<String>()
    if (!hasCameraPermission) missing.add(Manifest.permission.CAMERA)
    if (!hasLocationPermission) {
      missing.add(Manifest.permission.ACCESS_FINE_LOCATION)
      missing.add(Manifest.permission.ACCESS_COARSE_LOCATION)
    }
    if (missing.isNotEmpty()) {
      permissionsLauncher.launch(missing.toTypedArray())
    } else {
      fetchGps()
    }
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
      .statusBarsPadding()
      .navigationBarsPadding()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 16.dp, vertical = 12.dp)
  ) {
    CenteredFormContainer {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
      ) {
        IconButton(onClick = onCancel, modifier = Modifier.testTag("capture_back_button")) {
          Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = strings.cancel)
        }
        Text(
          text = if (isCheckOut) strings.checkOut else strings.checkIn,
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.primary
        )
      }

      Spacer(Modifier.height(8.dp))
      ShowroomLogoBanner(maxLogoHeight = 56.dp)
      Spacer(Modifier.height(14.dp))

      // Camera preview or captured selfie card
      Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .aspectRatio(3f / 4f)
              .clip(RoundedCornerShape(16.dp))
              .background(Color(0xFF0F172A)),
            contentAlignment = Alignment.Center
          ) {
            when {
              capturedPhotoPath != null -> {
                AsyncImage(
                  model = File(capturedPhotoPath!!),
                  contentDescription = if (isCheckOut) strings.checkOutSelfie else strings.checkInSelfie,
                  modifier = Modifier.fillMaxSize(),
                  contentScale = ContentScale.Crop
                )
              }
              !hasCameraPermission -> {
                Column(
                  modifier = Modifier.padding(24.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                  Icon(Icons.Outlined.CameraAlt, contentDescription = null, modifier = Modifier.size(48.dp), tint = Color.White)
                  Text(strings.cameraPermissionNeeded, color = Color.White, style = MaterialTheme.typography.bodyMedium)
                  Button(
                    onClick = {
                      permissionsLauncher.launch(
                        arrayOf(
                          Manifest.permission.CAMERA,
                          Manifest.permission.ACCESS_FINE_LOCATION,
                          Manifest.permission.ACCESS_COARSE_LOCATION
                        )
                      )
                    }
                  ) { Text(strings.grantPermission) }
                }
              }
              else -> {
                val previewView = remember { PreviewView(context) }
                DisposableEffect(lifecycleOwner) {
                  val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
                  val executor = ContextCompat.getMainExecutor(context)
                  cameraProviderFuture.addListener({
                    runCatching {
                      val provider = cameraProviderFuture.get()
                      val preview = Preview.Builder().build().also {
                        it.surfaceProvider = previewView.surfaceProvider
                      }
                      provider.unbindAll()
                      val selector = if (provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)) {
                        CameraSelector.DEFAULT_FRONT_CAMERA
                      } else {
                        CameraSelector.DEFAULT_BACK_CAMERA
                      }
                      provider.bindToLifecycle(lifecycleOwner, selector, preview, imageCapture)
                    }.onFailure {
                      captureError = it.message ?: "Unable to start front camera"
                    }
                  }, executor)
                  onDispose {
                    runCatching { cameraProviderFuture.get().unbindAll() }
                  }
                }
                AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
              }
            }
          }

          captureError?.let {
            Text(it, color = AbsentRed, style = MaterialTheme.typography.bodySmall)
          }

          if (capturedPhotoPath == null && hasCameraPermission) {
            Button(
              onClick = {
                isCapturing = true
                captureError = null
                val outFile = PhotoStorageHelper.createSelfieFile(
                  context,
                  if (isCheckOut) "${userId}_out" else "${userId}_in"
                )
                val outputOptions = ImageCapture.OutputFileOptions.Builder(outFile).build()
                imageCapture.takePicture(
                  outputOptions,
                  ContextCompat.getMainExecutor(context),
                  object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                      scope.launch {
                        capturedPhotoPath = PhotoStorageHelper.mirrorAndCompressSelfie(outFile)
                        isCapturing = false
                      }
                    }

                    override fun onError(exception: ImageCaptureException) {
                      captureError = exception.message ?: "Selfie capture failed"
                      isCapturing = false
                    }
                  }
                )
              },
              enabled = !isCapturing,
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("take_selfie_button")
            ) {
              if (isCapturing) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White)
              } else {
                Icon(Icons.Outlined.CameraAlt, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(strings.takeSelfie, fontWeight = FontWeight.Bold)
              }
            }
          } else if (capturedPhotoPath != null) {
            OutlinedButton(
              onClick = { capturedPhotoPath = null },
              modifier = Modifier.fillMaxWidth().testTag("retake_selfie_button")
            ) {
              Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text(strings.retake)
            }
          }
        }
      }

      Spacer(Modifier.height(14.dp))

      // GPS Location + Timestamp Confirmation Card
      Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Icon(
                Icons.Outlined.LocationOn,
                contentDescription = null,
                tint = if (locationState != null) PresentGreen else MaterialTheme.colorScheme.primary
              )
              Text(
                text = DateUtils.formatDateTime(System.currentTimeMillis()),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
              )
            }
            IconButton(onClick = { fetchGps() }, modifier = Modifier.testTag("retry_gps_button")) {
              Icon(Icons.Outlined.MyLocation, contentDescription = strings.retryGps)
            }
          }

          when {
            !hasLocationPermission -> {
              Text(strings.locationPermissionNeeded, color = AbsentRed, style = MaterialTheme.typography.bodySmall)
            }
            locationLoading -> {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                Text(strings.fetchingGps, style = MaterialTheme.typography.bodyMedium)
              }
            }
            locationState != null -> {
              val loc = locationState!!
              Text(loc.address, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
              Text(
                text = "${"%.5f".format(Locale.US, loc.latitude)}, ${"%.5f".format(Locale.US, loc.longitude)}  •  ${strings.accuracy}: ${"%.1f".format(Locale.US, loc.accuracyMeters)} m",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
            else -> {
              Text(
                text = locationError ?: "Waiting for GPS location...",
                style = MaterialTheme.typography.bodySmall,
                color = AbsentRed
              )
            }
          }
        }
      }

      Spacer(Modifier.height(16.dp))

      Button(
        onClick = {
          val loc = locationState ?: return@Button
          onConfirm(capturedPhotoPath, loc)
        },
        enabled = !isBusy && capturedPhotoPath != null && locationState != null,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
          .fillMaxWidth()
          .height(54.dp)
          .testTag("confirm_attendance_button")
      ) {
        if (isBusy) {
          CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp, color = Color.White)
        } else {
          Icon(Icons.Outlined.CheckCircle, contentDescription = null)
          Spacer(Modifier.width(8.dp))
          Text(
            text = if (isCheckOut) strings.confirmCheckOut else strings.confirmCheckIn,
            fontWeight = FontWeight.Bold
          )
        }
      }

      Spacer(Modifier.height(10.dp))

      OutlinedButton(
        onClick = onCancel,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("cancel_attendance_button")
      ) {
        Text(strings.cancel)
      }
    }
  }
}
