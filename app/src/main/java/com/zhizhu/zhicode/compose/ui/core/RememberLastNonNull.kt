package com.zhizhu.zhicode.compose.ui.core

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

/**
 * 记住最近一个非空值。
 *
 * 用于「退场动画期间内容不能跟着变空」的场景：调用方把可空的当前值传进来，
 * 返回最近一次非空的值，直到下一次非空值到来。
 *
 * 不含任何外观依赖，两套 skin 共用。
 */
@Composable
internal fun <T : Any> rememberLastNonNull(value: T?): T? {
    var last by remember { mutableStateOf<T?>(null) }
    if (value != null) last = value
    return last
}
