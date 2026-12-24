package com.example.ui

import com.example.ui.theme.GlassCard
import com.example.ui.theme.themedBackground
import com.example.ui.theme.ThemeAccent
import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.ui.theme.DarkCard
import com.example.ui.theme.PureBlack
import com.example.ui.theme.SubtleOutline
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import kotlinx.coroutines.delay
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

@Composable
fun QrScannerScreen(onClose: () -> Unit) {
  BackHandler(onBack = onClose)
  // The camera view stays dark even in a light theme.
  androidx.compose.runtime.DisposableEffect(Unit) {
    com.example.ui.theme.ThemeState.forceDark++
    onDispose { com.example.ui.theme.ThemeState.forceDark-- }
  }

  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current

  var hasCameraPermission by remember {
    mutableStateOf(
      ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED
    )
  }
  var permissionRequested by remember { mutableStateOf(false) }

  val permissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      hasCameraPermission = granted
      permissionRequested = true
    }

  // Re-check permission if user returns from app settings.
  DisposableEffect(lifecycleOwner) {
    val observer =
      LifecycleEventObserver { _, event ->
        if (event == Lifecycle.Event.ON_RESUME) {
          hasCameraPermission =
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
              PackageManager.PERMISSION_GRANTED
        }
      }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  LaunchedEffect(Unit) {
    if (!hasCameraPermission && !permissionRequested) {
      permissionLauncher.launch(Manifest.permission.CAMERA)
    }
  }

  var scannedText by remember { mutableStateOf<String?>(null) }
  var linkErrorMessage by remember { mutableStateOf<String?>(null) }
  var showCopiedMessage by remember { mutableStateOf(false) }
  val isScanningActive = remember { AtomicBoolean(true) }

  LaunchedEffect(showCopiedMessage) {
    if (showCopiedMessage) {
      delay(1_800L)
      showCopiedMessage = false
    }
  }

  Box(
    modifier =
      Modifier
        .fillMaxSize()
        .themedBackground(),
  ) {
    if (hasCameraPermission) {
      CameraPreviewWithMlKit(
        isScanningActive = isScanningActive,
        onCodeDetected = { detected ->
          if (scannedText == null) {
            isScanningActive.set(false)
            vibrateBriefly(context)
            scannedText = detected
            linkErrorMessage = null
            showCopiedMessage = false
          }
        },
        modifier = Modifier.fillMaxSize(),
      )

      // White square scan guide overlay in the center while scanning
      if (scannedText == null) {
        Box(
          modifier = Modifier.fillMaxSize(),
          contentAlignment = Alignment.Center,
        ) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(modifier = Modifier.size(220.dp)) {
              drawRoundRect(
                color = Color.White,
                topLeft = Offset.Zero,
                size = Size(size.width, size.height),
                cornerRadius = CornerRadius(16.dp.toPx(), 16.dp.toPx()),
                style = Stroke(width = 2.5.dp.toPx()),
              )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
              text = stringResource(R.string.scan_guide_hint),
              color = TextPrimary,
              fontSize = 14.sp,
              modifier =
                Modifier
                  .clip(RoundedCornerShape(8.dp))
                  .background(PureBlack.copy(alpha = 0.65f))
                  .padding(horizontal = 12.dp, vertical = 6.dp),
            )
          }
        }
      }
    } else {
      // Camera permission denied / rationale state
      Column(
        modifier =
          Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
      ) {
        Text(
          text = stringResource(R.string.camera_permission_message),
          color = TextPrimary,
          fontSize = 16.sp,
          textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(20.dp))
        Button(
          onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
          shape = RoundedCornerShape(12.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = ThemeAccent,
              contentColor = PureBlack,
            ),
          modifier = Modifier.heightIn(min = 48.dp).testTag("qr_retry_permission_button"),
        ) {
          Text(
            text = stringResource(R.string.grant_camera_permission),
            fontWeight = FontWeight.SemiBold,
          )
        }
        Spacer(modifier = Modifier.height(8.dp))
        TextButton(
          onClick = {
            val intent =
              Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.packageName, null),
              )
            context.startActivity(intent)
          },
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Text(
            text = stringResource(R.string.open_app_settings),
            color = TextSecondary,
          )
        }
      }
    }

    // Top-left Close button
    Box(
      modifier =
        Modifier
          .fillMaxWidth()
          .windowInsetsPadding(WindowInsets.safeDrawing)
          .padding(horizontal = 12.dp, vertical = 8.dp),
      contentAlignment = Alignment.TopStart,
    ) {
      TextButton(
        onClick = onClose,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        modifier =
          Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(PureBlack.copy(alpha = 0.7f))
            .testTag("qr_close_button"),
      ) {
        Text(
          text = stringResource(R.string.close_button_label),
          color = TextPrimary,
          fontSize = 16.sp,
        )
      }
    }

    // Result panel when a QR/barcode is detected
    val result = scannedText
    if (result != null) {
      val trimmed = result.trim()
      // Web links and other app links (upi:, mailto:, tel:, geo: ...) can be opened; unsafe kinds cannot.
      val isHttpLink =
        Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:\\S.*", RegexOption.DOT_MATCHES_ALL).matches(trimmed) &&
          !Regex("^(intent|javascript|file|content|data|wifi|begin|matmsg):", RegexOption.IGNORE_CASE).containsMatchIn(trimmed)

      val isUpi = trimmed.startsWith("upi:", ignoreCase = true)
      val upiUri = if (isUpi) Uri.parse(trimmed) else null
      val payee = upiUri?.getQueryParameter("pn").orEmpty()
      val upiId = upiUri?.getQueryParameter("pa").orEmpty()
      val amount = upiUri?.getQueryParameter("am").orEmpty()
      // Banks often decline a payment that another app starts, so payments are finished inside the payment app.
      val upiApps =
        if (isUpi)
          listOf(
              "Google Pay" to "com.google.android.apps.nbu.paisa.user",
              "PhonePe" to "com.phonepe.app",
              "Paytm" to "net.one97.paytm",
              "BHIM" to "in.org.npci.upiapp",
              "Amazon Pay" to "in.amazon.mShop.android.shopping",
            )
            .filter { context.packageManager.getLaunchIntentForPackage(it.second) != null }
        else emptyList()

      Box(
        modifier =
          Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(16.dp),
        contentAlignment = Alignment.Center,
      ) {
        Column(
          modifier =
            Modifier
              .fillMaxWidth()
              .widthIn(max = 600.dp)
              .clip(RoundedCornerShape(16.dp))
              .background(GlassCard)
              .padding(16.dp)
              .testTag("qr_result_panel"),
        ) {
          Text(
            text = stringResource(R.string.scanned_result_label),
            color = TextSecondary,
            fontSize = 13.sp,
          )
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = result,
            color = TextPrimary,
            fontSize = 16.sp,
            modifier =
              Modifier
                .fillMaxWidth()
                .heightIn(max = 140.dp)
                .verticalScroll(rememberScrollState()),
          )

          if (isUpi) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
              text =
                "Payment code" +
                  (if (payee.isNotEmpty()) " for $payee" else "") +
                  (if (upiId.isNotEmpty()) " ($upiId)" else "") +
                  (if (amount.isNotEmpty()) ", amount ₹$amount" else "") +
                  ". To keep your bank from declining it, scan this inside your payment app.",
              color = TextSecondary,
              fontSize = 13.sp,
            )
          }

          if (linkErrorMessage != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
              text = linkErrorMessage.orEmpty(),
              color = TextSecondary,
              fontSize = 13.sp,
            )
          }

          if (showCopiedMessage) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text = stringResource(R.string.copied_feedback),
              color = TextSecondary,
              fontSize = 13.sp,
            )
          }

          Spacer(modifier = Modifier.height(14.dp))

          Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            for ((label, pkg) in upiApps) {
              Button(
                onClick = {
                  context.packageManager.getLaunchIntentForPackage(pkg)?.let { context.startActivity(it) }
                },
                shape = RoundedCornerShape(10.dp),
                colors =
                  ButtonDefaults.buttonColors(
                    containerColor = ThemeAccent,
                    contentColor = PureBlack,
                  ),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
              ) {
                Text(text = "Open $label to scan and pay", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
              }
            }

            if (isUpi && upiId.isNotEmpty()) {
              TileButton(
                onClick = {
                  val clipboard =
                    context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                  clipboard.setPrimaryClip(ClipData.newPlainText("UPI ID", upiId))
                  showCopiedMessage = true
                },
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, SubtleOutline),
                colors = ButtonDefaults.outlinedButtonColors(containerColor = com.example.ui.theme.DarkCard, contentColor = TextPrimary),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
              ) {
                Text(text = "Copy UPI ID", fontSize = 14.sp)
              }
            }

            if (isHttpLink && !isUpi) {
              Button(
                onClick = {
                  val intent = Intent(Intent.ACTION_VIEW, Uri.parse(trimmed))
                  try {
                    context.startActivity(intent)
                  } catch (_: ActivityNotFoundException) {
                    linkErrorMessage = context.getString(R.string.cannot_open_link)
                  }
                },
                shape = RoundedCornerShape(10.dp),
                colors =
                  ButtonDefaults.buttonColors(
                    containerColor = ThemeAccent,
                    contentColor = PureBlack,
                  ),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("qr_open_link_button"),
              ) {
                Text(
                  text = stringResource(R.string.open_link),
                  fontWeight = FontWeight.SemiBold,
                  fontSize = 14.sp,
                )
              }
            }

            if (isHttpLink) {
              TileButton(
                onClick = {
                  // Lets the person pick the app (or the browser) for this link.
                  val chooser =
                    Intent.createChooser(Intent(Intent.ACTION_VIEW, Uri.parse(trimmed)), "Open with")
                  try {
                    context.startActivity(chooser)
                  } catch (_: ActivityNotFoundException) {
                    linkErrorMessage = context.getString(R.string.cannot_open_link)
                  }
                },
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, SubtleOutline),
                colors = ButtonDefaults.outlinedButtonColors(containerColor = com.example.ui.theme.DarkCard, contentColor = TextPrimary),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
              ) {
                Text(text = if (isUpi) "Pay through the link anyway" else "Open with…", fontSize = 14.sp)
              }
            }

            TileButton(
              onClick = {
                val clipboard =
                  context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("Scanned code", result))
                showCopiedMessage = true
              },
              shape = RoundedCornerShape(10.dp),
              border = BorderStroke(1.dp, SubtleOutline),
              colors = ButtonDefaults.outlinedButtonColors(containerColor = com.example.ui.theme.DarkCard, contentColor = TextPrimary),
              modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("qr_copy_button"),
            ) {
              Text(
                text = stringResource(R.string.copy),
                fontSize = 14.sp,
              )
            }

            TileButton(
              onClick = {
                scannedText = null
                linkErrorMessage = null
                showCopiedMessage = false
                isScanningActive.set(true)
              },
              shape = RoundedCornerShape(10.dp),
              border = BorderStroke(1.dp, SubtleOutline),
              colors = ButtonDefaults.outlinedButtonColors(containerColor = com.example.ui.theme.DarkCard, contentColor = TextPrimary),
              modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("qr_scan_again_button"),
            ) {
              Text(
                text = stringResource(R.string.scan_again),
                fontSize = 14.sp,
              )
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalGetImage::class)
@Composable
private fun CameraPreviewWithMlKit(
  isScanningActive: AtomicBoolean,
  onCodeDetected: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current

  val previewView = remember {
    PreviewView(context).apply {
      layoutParams =
        ViewGroup.LayoutParams(
          ViewGroup.LayoutParams.MATCH_PARENT,
          ViewGroup.LayoutParams.MATCH_PARENT,
        )
      scaleType = PreviewView.ScaleType.FILL_CENTER
    }
  }

  val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
  val barcodeScanner = remember {
    val options =
      BarcodeScannerOptions.Builder()
        .setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS)
        .build()
    BarcodeScanning.getClient(options)
  }

  DisposableEffect(lifecycleOwner) {
    val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
    val mainExecutor = ContextCompat.getMainExecutor(context)
    var boundProvider: ProcessCameraProvider? = null

    cameraProviderFuture.addListener(
      {
        val cameraProvider = cameraProviderFuture.get()
        boundProvider = cameraProvider

        val preview =
          Preview.Builder().build().also {
            it.surfaceProvider = previewView.surfaceProvider
          }

        val imageAnalysis =
          ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()

        imageAnalysis.setAnalyzer(cameraExecutor) { imageProxy ->
          if (!isScanningActive.get()) {
            imageProxy.close()
            return@setAnalyzer
          }

          val mediaImage = imageProxy.image
          if (mediaImage == null) {
            imageProxy.close()
            return@setAnalyzer
          }

          val inputImage =
            InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
          barcodeScanner
            .process(inputImage)
            .addOnSuccessListener { barcodes ->
              if (!isScanningActive.get()) return@addOnSuccessListener
              val match =
                barcodes.firstNotNullOfOrNull { barcode ->
                  barcode.rawValue?.takeIf { it.isNotBlank() }
                    ?: barcode.displayValue?.takeIf { it.isNotBlank() }
                }
              if (match != null) {
                mainExecutor.execute { onCodeDetected(match) }
              }
            }
            .addOnCompleteListener {
              imageProxy.close()
            }
        }

        try {
          cameraProvider.unbindAll()
          cameraProvider.bindToLifecycle(
            lifecycleOwner,
            CameraSelector.DEFAULT_BACK_CAMERA,
            preview,
            imageAnalysis,
          )
        } catch (_: Exception) {
          // Camera unavailable on device/emulator without camera hardware.
        }
      },
      mainExecutor,
    )

    onDispose {
      boundProvider?.unbindAll()
      barcodeScanner.close()
      cameraExecutor.shutdown()
    }
  }

  AndroidView(
    factory = { previewView },
    modifier = modifier,
  )
}

private fun vibrateBriefly(context: Context) {
  try {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
      manager?.defaultVibrator?.vibrate(
        VibrationEffect.createOneShot(60L, VibrationEffect.DEFAULT_AMPLITUDE)
      )
    } else {
      @Suppress("DEPRECATION")
      val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
      vibrator?.vibrate(VibrationEffect.createOneShot(60L, VibrationEffect.DEFAULT_AMPLITUDE))
    }
  } catch (_: Exception) {
    // Ignore vibration errors on devices without vibrator hardware.
  }
}
