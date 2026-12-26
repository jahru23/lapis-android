package id.lapis.vpn.feature.main

import android.os.Handler
import android.os.Looper
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ReaderException
import id.lapis.vpn.designsystem.LapisColors
import id.lapis.vpn.designsystem.LapisIcon
import id.lapis.vpn.designsystem.lapisStyle
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Scanner QR full-screen: CameraX Preview + ImageAnalysis, decode dengan ZXing MultiFormatReader.
 * Hasil pertama yang terbaca dikirim ke [onResult]; dialog ditutup lewat [onClose].
 */
@Composable
fun QrScannerDialog(
    onResult: (String) -> Unit,
    onClose: () -> Unit,
) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        val context = androidx.compose.ui.platform.LocalContext.current
        val lifecycleOwner = LocalLifecycleOwner.current
        val currentOnResult by rememberUpdatedState(onResult)
        val mainExecutor = remember {
            val handler = Handler(Looper.getMainLooper())
            Executor { command -> handler.post(command) }
        }
        val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
        val cameraProviderRef = remember { arrayOfNulls<ProcessCameraProvider>(1) }
        var cameraError by remember { mutableStateOf<String?>(null) }

        DisposableEffect(Unit) {
            onDispose {
                cameraProviderRef[0]?.unbindAll()
                analysisExecutor.shutdown()
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    val previewView = PreviewView(ctx).apply {
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                    }
                    val providerFuture = ProcessCameraProvider.getInstance(ctx)
                    providerFuture.addListener(
                        {
                            try {
                                val provider = providerFuture.get()
                                cameraProviderRef[0] = provider
                                val preview = Preview.Builder().build().also {
                                    it.setSurfaceProvider(previewView.surfaceProvider)
                                }
                                val analysis = ImageAnalysis.Builder()
                                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                    .build()
                                val handled = AtomicBoolean(false)
                                analysis.setAnalyzer(analysisExecutor) { proxy ->
                                    if (handled.get()) {
                                        proxy.close()
                                        return@setAnalyzer
                                    }
                                    val decoded = decodeQr(proxy)
                                    proxy.close()
                                    if (decoded != null && handled.compareAndSet(false, true)) {
                                        mainExecutor.execute { currentOnResult(decoded) }
                                    }
                                }
                                provider.unbindAll()
                                provider.bindToLifecycle(
                                    lifecycleOwner,
                                    CameraSelector.DEFAULT_BACK_CAMERA,
                                    preview,
                                    analysis,
                                )
                            } catch (_: Throwable) {
                                mainExecutor.execute { cameraError = "Kamera tidak tersedia" }
                            }
                        },
                        mainExecutor,
                    )
                    previewView
                },
            )

            // Bingkai bidik
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(240.dp)
                    .border(2.dp, LapisColors.lime, RoundedCornerShape(24.dp)),
            )

            // Header scanner
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Pindai QR",
                    modifier = Modifier.weight(1f),
                    style = lapisStyle(16, FontWeight.SemiBold, Color.White, lineHeight = 20),
                )
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color(0x66000000))
                        .clickable(onClick = onClose),
                    contentAlignment = Alignment.Center,
                ) {
                    LapisIcon(LapisIcon.CLOSE, tint = Color.White, size = 20.dp, strokeWidth = 2.2f)
                }
            }

            cameraError?.let { message ->
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = message,
                        style = lapisStyle(13, FontWeight.Medium, Color.White, lineHeight = 18),
                    )
                    Spacer(Modifier.size(12.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0x66000000))
                            .clickable(onClick = onClose)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = "Tutup",
                            style = lapisStyle(13, FontWeight.SemiBold, Color.White, lineHeight = 18),
                        )
                    }
                }
            }

            Spacer(Modifier.navigationBarsPadding())
        }
    }
}

private fun decodeQr(proxy: ImageProxy): String? {
    val image = proxy.image ?: return null
    val plane = image.planes.firstOrNull() ?: return null
    val width = image.width
    val height = image.height
    if (width <= 0 || height <= 0) return null
    val buffer = plane.buffer
    buffer.rewind()
    val rowStride = plane.rowStride
    val yBytes = ByteArray(width * height)
    if (rowStride == width) {
        val count = minOf(yBytes.size, buffer.remaining())
        if (count <= 0) return null
        buffer.get(yBytes, 0, count)
    } else {
        val row = ByteArray(rowStride)
        var offset = 0
        for (y in 0 until height) {
            val remaining = buffer.remaining()
            if (remaining <= 0) break
            val toRead = minOf(rowStride, remaining)
            buffer.get(row, 0, toRead)
            val copyLen = minOf(width, toRead)
            System.arraycopy(row, 0, yBytes, offset, copyLen)
            offset += width
        }
    }
    val source = PlanarYUVLuminanceSource(yBytes, width, height, 0, 0, width, height, false)
    val bitmap = BinaryBitmap(HybridBinarizer(source))
    val reader = MultiFormatReader().apply {
        setHints(
            mapOf(
                DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
                DecodeHintType.TRY_HARDER to true,
            ),
        )
    }
    return try {
        val result = reader.decodeWithState(bitmap)
        result.text?.trim()?.takeIf { it.isNotEmpty() }
    } catch (_: ReaderException) {
        null
    } catch (_: Throwable) {
        null
    } finally {
        reader.reset()
    }
}
