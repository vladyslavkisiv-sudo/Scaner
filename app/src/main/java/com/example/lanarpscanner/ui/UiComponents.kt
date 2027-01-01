package com.example.lanarpscanner.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.LaptopMac
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.lanarpscanner.DeviceType
import com.example.lanarpscanner.ScannerColors

@Composable
internal fun SmallBadge(text: String, textColor: Color, bgColor: Color) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = bgColor
    ) {
        Text(
            text = text,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = textColor,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            maxLines = 1
        )
    }
}

@Composable
internal fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = ScannerColors.Surface,
        border = BorderStroke(1.dp, ScannerColors.Border)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                value,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = ScannerColors.Accent
            )
            Text(label, fontSize = 11.sp, color = ScannerColors.TextSecondary)
        }
    }
}

@Composable
internal fun DetailRow(label: String, value: String, mono: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(label, fontSize = 13.sp, color = ScannerColors.TextSecondary, modifier = Modifier.weight(0.4f))
        Text(
            text = value,
            fontSize = 13.sp,
            fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default,
            fontWeight = FontWeight.Medium,
            color = ScannerColors.TextPrimary,
            modifier = Modifier.weight(0.6f)
        )
    }
}

@Composable
internal fun scannerTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = ScannerColors.Accent,
    unfocusedBorderColor = ScannerColors.Border,
    focusedContainerColor = ScannerColors.Surface,
    unfocusedContainerColor = ScannerColors.Surface,
    focusedTextColor = ScannerColors.TextPrimary,
    unfocusedTextColor = ScannerColors.TextPrimary,
    focusedLabelColor = ScannerColors.Accent,
    unfocusedLabelColor = ScannerColors.TextSecondary,
    cursorColor = ScannerColors.Accent
)

internal fun deviceStyle(type: DeviceType): Triple<ImageVector, Color, Color> = when (type) {
    DeviceType.ROUTER -> Triple(Icons.Rounded.Router, ScannerColors.Accent, ScannerColors.AccentMuted)
    DeviceType.THIS_DEVICE -> Triple(Icons.Rounded.Smartphone, ScannerColors.Secondary, ScannerColors.SecondaryMuted)
    DeviceType.PC -> Triple(Icons.Rounded.Computer, ScannerColors.Secondary, ScannerColors.SecondaryMuted)
    DeviceType.APPLE -> Triple(Icons.Rounded.LaptopMac, Color(0xFFE0E6ED), Color(0x26E0E6ED))
    DeviceType.PHONE -> Triple(Icons.Rounded.Smartphone, ScannerColors.Accent, ScannerColors.AccentMuted)
    DeviceType.TV_MEDIA -> Triple(Icons.Rounded.Tv, ScannerColors.Warning, ScannerColors.WarningMuted)
    DeviceType.PRINTER -> Triple(Icons.Rounded.Print, Color(0xFFB39DDB), Color(0x26B39DDB))
    DeviceType.SERVER_IOT -> Triple(Icons.Rounded.Memory, ScannerColors.Warning, ScannerColors.WarningMuted)
    DeviceType.UNKNOWN -> Triple(Icons.Rounded.Devices, ScannerColors.TextSecondary, ScannerColors.SurfaceVariant)
}

internal fun copyToClipboard(context: Context, label: String, value: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    val copied = runCatching {
        requireNotNull(clipboard).setPrimaryClip(ClipData.newPlainText(label, value))
    }.isSuccess
    if (!copied) {
        Toast.makeText(context, "Не удалось скопировать данные", Toast.LENGTH_SHORT).show()
    } else if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        Toast.makeText(context, "$label скопирован", Toast.LENGTH_SHORT).show()
    }
}

internal fun openInBrowser(context: Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }.onFailure {
        Toast.makeText(context, "Не удалось открыть $url", Toast.LENGTH_SHORT).show()
    }
}
