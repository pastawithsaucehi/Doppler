package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R
import com.example.audio.WebAudioReference
import com.example.ui.theme.DopplerAmber
import com.example.ui.theme.DopplerCyan
import com.example.ui.theme.DopplerEmerald
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LabBackground
import com.example.ui.theme.LabOutline
import com.example.ui.theme.LabSurface
import com.example.ui.theme.LabSurfaceElevated
import com.example.ui.theme.MonoReadoutStyle
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.HudTelemetry
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DspInspectorSheet(
    telemetry: HudTelemetry,
    onDismiss: () -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = LabSurface,
        contentColor = TextPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.dsp_sheet_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = DopplerCyan.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, DopplerCyan.copy(alpha = 0.45f)),
                ) {
                    Text(
                        text = "v${BuildConfig.VERSION_NAME}",
                        style = MonoReadoutStyle.copy(fontSize = 11.sp),
                        color = DopplerCyan,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }

            // Live Node-Chain Diagram
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                NodePill(
                    title = "OSC LUT",
                    value = "${telemetry.emittedFreqHz.roundToInt()} Hz",
                    accent = DopplerEmerald,
                    modifier = Modifier.weight(1f),
                )
                NodePill(
                    title = "DETUNE",
                    value = "${if (telemetry.detuneCents >= 0f) "+" else ""}${telemetry.detuneCents.roundToInt()} ¢",
                    accent = DopplerCyan,
                    modifier = Modifier.weight(1f),
                )
                NodePill(
                    title = "LPF AIR",
                    value = "${telemetry.lowpassCutoffHz.roundToInt()} Hz",
                    accent = DopplerAmber,
                    modifier = Modifier.weight(1f),
                )
                NodePill(
                    title = "GAIN",
                    value = "${(telemetry.gain * 100f).roundToInt()}%",
                    accent = DopplerEmerald,
                    modifier = Modifier.weight(1f),
                )
            }

            Text(
                text = "Web Audio API Reference (GainNode + Detune Cents Chain)",
                style = MaterialTheme.typography.titleSmall,
                color = TextSecondary,
            )

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = LabBackground,
                border = BorderStroke(1.dp, LabOutline),
            ) {
                Text(
                    text = WebAudioReference.WEB_AUDIO_JS_CODE,
                    style = MonoReadoutStyle.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 10.sp,
                        lineHeight = 14.sp,
                    ),
                    color = DopplerCyan,
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(12.dp),
                )
            }

            Button(
                onClick = {
                    clipboard.setText(AnnotatedString(WebAudioReference.WEB_AUDIO_JS_CODE))
                    copied = true
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("copy_webaudio_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = DopplerCyan,
                    contentColor = LabBackground,
                ),
            ) {
                Icon(
                    imageVector = Icons.Rounded.ContentCopy,
                    contentDescription = stringResource(R.string.dsp_copy_webaudio),
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(if (copied) R.string.dsp_copied else R.string.dsp_copy_webaudio),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun NodePill(
    title: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = LabSurfaceElevated,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(title, style = MaterialTheme.typography.labelSmall, color = TextMuted)
            Text(value, style = MonoReadoutStyle.copy(fontSize = 11.sp), color = accent)
        }
    }
}
