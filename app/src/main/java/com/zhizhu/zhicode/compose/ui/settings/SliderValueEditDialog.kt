package com.zhizhu.zhicode.compose.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.zhizhu.zhicode.compose.theme.ZhiRadius
import com.zhizhu.zhicode.compose.ui.ZhiTextField
import com.zhizhu.zhicode.compose.ui.dialogs.DialogWideInsideMargin
import com.zhizhu.zhicode.compose.ui.dialogs.DialogWideOutsideMargin
import com.zhizhu.zhicode.compose.ui.dialogs.PrimaryButton
import com.zhizhu.zhicode.compose.ui.dialogs.SecondaryButton
import com.zhizhu.zhicode.compose.ui.dialogs.ZhiDialogWidth
import com.zhizhu.zhicode.compose.ui.pages.LocalZhiPageSet
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * 滑杆数值的编辑弹窗：居中标题 + 大圆角单行输入框 + 等宽两按钮。
 *
 * @param scale 真值换算到显示单位的倍数，百分数传 `100f`。
 * @param unit 输入框为空时的提示单位。
 */
@Composable
internal fun SliderValueEditDialog(
    title: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onConfirm: (Float) -> Unit,
    onDismiss: () -> Unit,
    scale: Float = 1f,
    unit: String = "",
) {
    val start = valueRange.start * scale
    val end = valueRange.endInclusive * scale
    var text by remember { mutableStateOf(editValueText(value * scale)) }
    val parsed = text.trim().toFloatOrNull()
    // 三档错误文案：非数字 / 低于下限 / 高于上限。
    val errorText = when {
        parsed == null -> "必须是数字"
        parsed < start -> "不能小于 ${editValueText(start)}"
        parsed > end -> "不能大于 ${editValueText(end)}"
        else -> ""
    }
    // 非法输入不进值，只留在框里等用户改。
    val confirm = {
        val typed = text.trim().toFloatOrNull()
        if (typed != null && typed in start..end) {
            onConfirm((typed / scale).coerceIn(valueRange.start, valueRange.endInclusive))
            onDismiss()
        }
    }

    if (LocalZhiPageSet.current.isM3e) {
        M3eValueEditDialogBody(title, text, { text = it }, errorText, unit, onDismiss, confirm)
    } else {
        OverlayDialog(
            show = true,
            onDismissRequest = onDismiss,
            largeScreen = true,
            maxWidth = ZhiDialogWidth.Regular,
            outsideMargin = DialogWideOutsideMargin,
            insideMargin = DialogWideInsideMargin,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    text = title,
                    fontSize = MiuixTheme.textStyles.title3.fontSize,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                )
                ZhiTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = unit.ifEmpty { "数值" },
                    useLabelAsPlaceholder = true,
                    singleLine = true,
                    cornerRadius = ZhiRadius.card,
                    keyboardOptions = numberKeyboardOptions(),
                    onKeyboardAction = { confirm() },
                )
                if (errorText.isNotEmpty()) {
                    Text(
                        text = errorText,
                        color = MiuixTheme.colorScheme.error,
                        fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    SecondaryButton(text = "取消", onClick = onDismiss, modifier = Modifier.weight(1f))
                    PrimaryButton(text = "确定", onClick = confirm, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun M3eValueEditDialogBody(
    title: String,
    text: String,
    onTextChange: (String) -> Unit,
    errorText: String,
    unit: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val focusManager = LocalFocusManager.current
    BasicAlertDialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.9f).widthIn(max = 560.dp),
            shape = MaterialTheme.shapes.extraLarge,
            color = scheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                androidx.compose.material3.Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurface,
                    textAlign = TextAlign.Center,
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = onTextChange,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = {
                        androidx.compose.material3.Text(
                            text = unit.ifEmpty { "数值" },
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    },
                    textStyle = MaterialTheme.typography.bodyLarge,
                    singleLine = true,
                    isError = errorText.isNotEmpty(),
                    supportingText = if (errorText.isEmpty()) {
                        null
                    } else {
                        {
                            androidx.compose.material3.Text(
                                text = errorText,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    },
                    shape = MaterialTheme.shapes.large,
                    keyboardOptions = numberKeyboardOptions(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    ValueDialogButton(
                        text = "取消",
                        filled = false,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            focusManager.clearFocus(true)
                            onDismiss()
                        },
                    )
                    ValueDialogButton(
                        text = "确定",
                        filled = true,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            focusManager.clearFocus(true)
                            onConfirm()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ValueDialogButton(
    text: String,
    filled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Button(
        onClick = onClick,
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        colors = if (filled) {
            ButtonDefaults.buttonColors(
                containerColor = scheme.primary,
                contentColor = scheme.onPrimary,
            )
        } else {
            ButtonDefaults.filledTonalButtonColors(
                containerColor = scheme.secondaryContainer,
                contentColor = scheme.onSecondaryContainer,
            )
        },
    ) {
        androidx.compose.material3.Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

private fun numberKeyboardOptions() = KeyboardOptions(
    keyboardType = KeyboardType.Number,
    imeAction = ImeAction.Done,
)

/** `1234.00` → `1234`，`0.5` → `0.5`。 */
private fun editValueText(value: Float): String =
    BigDecimal(value.toDouble())
        .setScale(2, RoundingMode.HALF_UP)
        .stripTrailingZeros()
        .toPlainString()
