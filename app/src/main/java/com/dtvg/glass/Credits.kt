package com.dtvg.glass

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * 鸣谢: upstream projects this app is built on / learned from, and the
 * libraries actually packaged (checked against build.gradle.kts and the
 * interface layer). Simple list: GitHub avatar + name, description below.
 * Tapping a row opens the project page.
 */
data class Credit(
    val name: String,
    val description: String,
    /** GitHub user/org for the avatar, null when there is no single account. */
    val githubUser: String?,
    val url: String,
)

val CREDITS: List<Credit> = listOf(
    // ---- 上游与思路 ----
    Credit(
        "DTV / dtv_mobile 上游",
        "桌面端 DTV 与移动端 dtv_mobile：接口与弹幕层、局域网同步协议",
        "chen-zeong",
        "https://github.com/chen-zeong/DTV",
    ),
    Credit(
        "专注直播 Focus Live",
        "superxyline/purelive：快手接口行为与多端同步、续流思路参考（未抄代码）",
        "superxyline",
        "https://github.com/superxyline/purelive",
    ),
    Credit(
        "纯粹直播 pure_live",
        "liuchuancong/pure_live：多平台聚合与功能形态思路参考（未抄代码）",
        "liuchuancong",
        "https://github.com/liuchuancong/pure_live",
    ),
    Credit(
        "douyin-parse-danmu",
        "chenggx：抖音 webmssdk 签名脚本（getSignature）",
        "chenggx",
        "https://github.com/chenggx/douyin-parse-danmu",
    ),
    Credit(
        "bilibili-API-collect",
        "SocialSisterYi：B站 WBI 签名等接口文档",
        "SocialSisterYi",
        "https://github.com/SocialSisterYi/bilibili-API-collect",
    ),
    Credit(
        "KernelSU",
        "tiann/KernelSU：设置页与主题规范的对齐参考",
        "tiann",
        "https://github.com/tiann/KernelSU",
    ),
    // ---- 实际使用的库 ----
    Credit(
        "Kyant AndroidLiquidGlass",
        "Kyant0：液态玻璃 backdrop / shapes 组件",
        "Kyant0",
        "https://github.com/Kyant0/AndroidLiquidGlass",
    ),
    Credit(
        "Miuix",
        "yukonga：HyperOS 风格 Compose 组件库（UI/图标/偏好/模糊/玻璃）",
        "yukonga",
        "https://github.com/yukonga/miuix",
    ),
    Credit(
        "AndroidX Media3",
        "ExoPlayer 播放器与 HLS 支持",
        "androidx",
        "https://github.com/androidx/media",
    ),
    Credit(
        "Jetpack Compose / Material3",
        "AndroidX：界面框架与 Material 3 Expressive 组件",
        "androidx",
        "https://github.com/androidx/androidx",
    ),
    Credit(
        "Kotlin / Ktor / Coroutines",
        "JetBrains：语言、网络客户端与协程",
        "JetBrains",
        "https://github.com/JetBrains/kotlin",
    ),
    Credit(
        "Coil",
        "coil-kt：封面与头像图片加载",
        "coil-kt",
        "https://github.com/coil-kt/coil",
    ),
    Credit(
        "OkHttp",
        "Square：弹幕 WebSocket 与网络引擎",
        "square",
        "https://github.com/square/okhttp",
    ),
    Credit(
        "QuickJS",
        "Cash App：抖音签名脚本的 JS 运行时",
        "cashapp",
        "https://github.com/cashapp/quickjs",
    ),
    Credit(
        "Rhino",
        "Mozilla：斗鱼取流签名脚本的 JS 运行时",
        "mozilla",
        "https://github.com/mozilla/rhino",
    ),
    Credit(
        "ZXing",
        "二维码解码（扫码导入）",
        "zxing",
        "https://github.com/zxing/zxing",
    ),
    Credit(
        "MaterialKolor",
        "jordond：Material 动态取色（material-color-utilities）",
        "jordond",
        "https://github.com/jordond/materialKolor",
    ),
    Credit(
        "HiddenApiBypass",
        "LSPosed：预测性返回开关的隐藏 API 调用",
        "LSPosed",
        "https://github.com/LSPosed/AndroidHiddenApiBypass",
    ),
)

@Composable
fun CreditsSheet(
    state: AppState,
    backdrop: top.yukonga.miuix.kmp.blur.LayerBackdrop? = null,
    onDismissRequest: () -> Unit,
) {
    if (state.uiMode == UiModePref.Miuix) {
        MiuixCreditsSheet(backdrop, onDismissRequest)
    } else {
        MaterialCreditsSheet(onDismissRequest)
    }
}

@Composable
private fun MiuixCreditsSheet(
    backdrop: top.yukonga.miuix.kmp.blur.LayerBackdrop?,
    onDismissRequest: () -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    val maxHeight = (LocalConfiguration.current.screenHeightDp * 0.82f).dp
    top.yukonga.miuix.kmp.glass.GlassBottomSheet(
        show = true,
        onDismissRequest = onDismissRequest,
        backdrop = backdrop,
        title = "鸣谢",
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth()
                .heightIn(max = maxHeight)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items(CREDITS, key = { it.name }) { credit ->
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .clickable { runCatching { uriHandler.openUri(credit.url) } }
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    RemoteImage(
                        credit.githubUser?.let { "https://github.com/$it.png?size=128" },
                        credit.name,
                        credit.name,
                        Modifier.size(44.dp).clip(CircleShape),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        top.yukonga.miuix.kmp.basic.Text(
                            credit.name,
                            style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.body1,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        top.yukonga.miuix.kmp.basic.Text(
                            credit.description,
                            style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.footnote1,
                            color = top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MaterialCreditsSheet(onDismissRequest: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    val maxHeight = (LocalConfiguration.current.screenHeightDp * 0.82f).dp
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "鸣谢",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = maxHeight),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(CREDITS, key = { it.name }) { credit ->
                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .clickable { runCatching { uriHandler.openUri(credit.url) } }
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        RemoteImage(
                            credit.githubUser?.let { "https://github.com/$it.png?size=128" },
                            credit.name,
                            credit.name,
                            Modifier.size(44.dp).clip(CircleShape),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                credit.name,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                credit.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}
