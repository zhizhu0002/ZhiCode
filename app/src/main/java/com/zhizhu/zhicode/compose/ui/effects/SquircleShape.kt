package com.zhizhu.zhicode.compose.ui.effects

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp

@Composable
internal fun ZhiSquircle(cornerRadius: Dp): Shape = RoundedCornerShape(cornerRadius)
