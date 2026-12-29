package com.alpha.spendtracker.ui.components

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ShoppingBasket
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.alpha.spendtracker.R
import com.alpha.spendtracker.data.Spend
import com.alpha.spendtracker.data.SpendRecap
import com.alpha.spendtracker.ui.theme.BrandAccentMint
import com.alpha.spendtracker.ui.theme.Radius
import com.alpha.spendtracker.ui.theme.Sizes
import com.alpha.spendtracker.ui.theme.Spacing
import com.alpha.spendtracker.ui.theme.asMoney
import com.alpha.spendtracker.ui.theme.isAppInDarkTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeeklyWrappedSheet(
    spends: List<Spend>,
    initialWeekKey: String,
    currency: String,
    sheetState: SheetState,
    onDismiss: () -> Unit
) {
    var weekKey by rememberSaveable { mutableStateOf(initialWeekKey) }

    val tz = java.util.TimeZone.getDefault()
    val locale = LocalConfiguration.current.locales[0]
    val now = System.currentTimeMillis()

    val currentWeekStart = remember(weekKey) { 
        val parts = weekKey.split("-").mapNotNull { it.toIntOrNull() }
        if (parts.size == 3) {
            val cal = Calendar.getInstance().apply { 
                clear()
                set(parts[0], parts[1] - 1, parts[2])
            }
            cal.timeInMillis
        } else now
    }
    
    val weekPeriod = remember(currentWeekStart) {
        val cal = Calendar.getInstance().apply { timeInMillis = currentWeekStart }
        SpendRecap.weekContaining(cal.timeInMillis, tz)
    }

    val wrapped = remember(spends, weekPeriod) { SpendRecap.weekly(spends, weekPeriod, tz) }

    val weekLabel = remember(weekPeriod, locale) {
        val format = SimpleDateFormat("MMM d", locale)
        "${format.format(weekPeriod.start)} - ${format.format(weekPeriod.endExclusive - 1)}"
    }
    val symbol = SpendRecap.currencySymbol(currency)
    val money = { amount: Double -> "$symbol${formatCurrencyRounded(amount)}" }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cardLayer = rememberGraphicsLayer()
    val shareChooser = stringResource(R.string.wrapped_share_chooser)
    val shareText = stringResource(R.string.wrapped_share_text, weekLabel)

    fun shiftWeek(delta: Int) {
        val cal = Calendar.getInstance().apply { timeInMillis = weekPeriod.start; add(Calendar.WEEK_OF_YEAR, delta) }
        weekKey = SpendRecap.dayKey(cal.timeInMillis, tz)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        val isCurrentWeek = now >= weekPeriod.start && now < weekPeriod.endExclusive
        val sheetColor = MaterialTheme.colorScheme.surfaceContainerLow
        
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.lg)
                .navigationBarsPadding()
                .padding(bottom = Spacing.lg)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                IconButton(onClick = { shiftWeek(-1) }) {
                    Icon(Icons.Rounded.ChevronLeft, contentDescription = stringResource(R.string.wrapped_previous_month))
                }
                Text(
                    text = stringResource(R.string.wrapped_title, weekLabel),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                IconButton(onClick = { shiftWeek(1) }, enabled = !isCurrentWeek) {
                    Icon(Icons.Rounded.ChevronRight, contentDescription = stringResource(R.string.wrapped_next_month))
                }
            }
            Spacer(modifier = Modifier.height(Spacing.md))

            Box(
                modifier = Modifier
                    .interactiveFoilTilt()
                    .drawWithContent {
                        cardLayer.record { this@drawWithContent.drawContent() }
                        drawLayer(cardLayer)
                    }
                    .background(sheetColor)
            ) {
                WeeklyWrappedCard(wrapped = wrapped, weekLabel = weekLabel, money = money)
            }

            Spacer(modifier = Modifier.height(Spacing.lg))
            Button(
                onClick = {
                    scope.launch {
                        val bitmap = cardLayer.toImageBitmap().asAndroidBitmap()
                        shareWrappedImage(context, bitmap, shareText, shareChooser)
                    }
                },
                enabled = wrapped != null,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = Sizes.minTouchTarget),
                shape = RoundedCornerShape(Radius.md),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    disabledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                )
            ) {
                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(Spacing.sm))
                Text(stringResource(R.string.wrapped_share), fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun WeeklyWrappedCard(
    wrapped: SpendRecap.WeeklyRecap?,
    weekLabel: String,
    money: (Double) -> String
) {
    val isDark = isAppInDarkTheme
    val decreaseColor = if (isDark) BrandAccentMint else Color(0xFF0C8174)
    val purposeColors = getPurposeColors()

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(Radius.lg),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.04f),
            contentColor = MaterialTheme.colorScheme.onSurface
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.padding(Spacing.lg)) {
            Text(
                text = stringResource(R.string.wrapped_total_spent, weekLabel),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(Spacing.xs))
            Text(
                text = if (wrapped != null) money(wrapped.total) else money(0.0),
                style = MaterialTheme.typography.displaySmall.asMoney(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(Spacing.xs))
            val change = wrapped?.changePct
            Text(
                text = when {
                    wrapped == null -> stringResource(R.string.wrapped_empty)
                    change == null -> pluralStringResource(R.plurals.wrapped_transactions, wrapped.count, wrapped.count)
                    abs(change) < 0.5 -> stringResource(R.string.wrapped_change_same)
                    change < 0 -> stringResource(R.string.wrapped_change_less, abs(change).roundToInt())
                    else -> stringResource(R.string.wrapped_change_more, change.roundToInt())
                },
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = when {
                    change == null || wrapped == null || abs(change) < 0.5 -> MaterialTheme.colorScheme.onSurfaceVariant
                    change < 0 -> decreaseColor
                    else -> MaterialTheme.colorScheme.error
                }
            )

            if (wrapped != null) {
                Spacer(modifier = Modifier.height(Spacing.md))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f), thickness = 1.dp)
                Spacer(modifier = Modifier.height(Spacing.xs))

                WrappedStatRow(
                    icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                    label = stringResource(R.string.wrapped_biggest),
                    value = wrapped.biggest.notes.ifBlank { getLocalizedPresetName(wrapped.biggest.purpose) },
                    detail = money(wrapped.biggest.amount)
                )
                
                wrapped.topItem?.let { top ->
                    WrappedStatRow(
                        icon = Icons.Rounded.ShoppingBasket,
                        label = stringResource(R.string.wrapped_most_on),
                        value = top.label,
                        detail = "${money(top.total)} · ${pluralStringResource(R.plurals.wrapped_times, top.count, top.count)}"
                    )
                }
            }
        }
    }
}

@Composable
private fun WrappedStatRow(
    label: String,
    value: String,
    detail: String,
    icon: ImageVector? = null,
    leadingIcon: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md)
    ) {
        if (leadingIcon != null) {
            leadingIcon()
        } else if (icon != null) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.size(36.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = detail,
            style = MaterialTheme.typography.bodyMedium.asMoney(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

private suspend fun shareWrappedImage(context: Context, bitmap: Bitmap, text: String, chooserTitle: String) {
    val uri = withContext(Dispatchers.IO) {
        try {
            val file = File(context.cacheDir, "spendly_wrapped.png")
            FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
        } catch (e: Exception) {
            Log.e("WeeklyWrappedSheet", "Could not write Wrapped image", e)
            null
        }
    } ?: return
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_TEXT, text)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, chooserTitle))
}
