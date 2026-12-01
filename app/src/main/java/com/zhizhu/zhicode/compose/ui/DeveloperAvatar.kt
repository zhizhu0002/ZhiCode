package com.zhizhu.zhicode.compose.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.zhizhu.zhicode.compose.R

internal data class ProjectDeveloper(val name: String, val login: String, val avatar: Int) {
    val profileUrl: String get() = "https://github.com/$login"
}

internal val projectDevelopers = listOf(
    ProjectDeveloper("zhizhu0002", "zhizhu0002", R.drawable.developer_zhizhu0002),
    ProjectDeveloper("xc3", "xc3qaq", R.drawable.developer_xc3qaq),
)

@Composable
internal fun DeveloperAvatar(developer: ProjectDeveloper) {
    Image(
        painter = painterResource(developer.avatar),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier.size(44.dp).clip(CircleShape),
    )
}
