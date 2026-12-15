package app.biliflow

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

/**
 * Apple Account / Settings-style Profile Screen with Inset Grouped Sections.
 */
@Composable
fun ProfileScreen(
    model: MainViewModel,
    library: (String) -> Unit,
    settings: () -> Unit,
    login: () -> Unit
) {
    val apple = LocalAppleColors.current
    var confirmLogout by remember { mutableStateOf(false) }
    RegisterBackdropBlur(confirmLogout)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(apple.systemGroupedBackground)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 12.dp, bottom = 124.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // Large Title Header with trailing Settings button (Apple Settings / App Store pattern)
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "我的",
                style = MaterialTheme.typography.displaySmall,
                color = apple.label,
                modifier = Modifier.weight(1f)
            )
            val nextTheme = when (model.theme) {
                "white" -> "dark"
                "dark" -> "system"
                else -> "white"
            }
            val themeIcon = when (model.theme) {
                "white" -> Icons.Rounded.LightMode
                "dark" -> Icons.Rounded.DarkMode
                else -> Icons.Rounded.BrightnessAuto
            }
            LiquidGlassCircleButton(onClick = { model.updateTheme(nextTheme) }, size = 40.dp) {
                InterfaceIcon(themeIcon, "切换明暗主题", Modifier.size(20.dp), tint = apple.label)
            }
            Spacer(Modifier.width(8.dp))
            LiquidGlassCircleButton(onClick = settings, size = 40.dp) {
                InterfaceIcon(Icons.Rounded.Tune, "外观设置", Modifier.size(20.dp), tint = apple.label)
            }
        }

        // Apple Account Card
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = apple.secondarySystemGroupedBackground,
            border = if (apple.isDark) BorderStroke(0.5.dp, apple.separator.copy(alpha = 0.55f)) else null,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .clickable(enabled = !model.appAuthorized, onClick = login)
        ) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = apple.tertiarySystemFill,
                        modifier = Modifier.size(58.dp)
                    ) {
                        if (model.account != null) {
                            AsyncImage(
                                model = model.account!!.avatar,
                                contentDescription = "账号头像",
                                modifier = Modifier.fillMaxSize().clip(CircleShape),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Rounded.AccountCircle,
                                    contentDescription = null,
                                    modifier = Modifier.size(38.dp),
                                    tint = apple.secondaryLabel
                                )
                            }
                        }
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = model.account?.name ?: "登录哔哩哔哩账号",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = apple.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = when {
                                model.appAuthorized -> "App 授权已连接 · 同步推荐与动态"
                                model.account == null -> "解锁个性化推荐、关注动态与稍后再看"
                                else -> "点击完成 App 授权以同步账号数据"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (model.appAuthorized) apple.secondaryLabel else apple.accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (!model.appAuthorized) {
                        Icon(
                            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = apple.tertiaryLabel,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                HorizontalDivider(thickness = 0.5.dp, color = apple.separator, modifier = Modifier.padding(horizontal = 16.dp))
                // 3-column metrics strip
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ProfileStatCell(
                        count = "${model.favorites.size}",
                        label = "本地收藏",
                        modifier = Modifier.weight(1f).clickable { library("我的收藏") }
                    )
                    VerticalDivider(Modifier.height(26.dp), thickness = 0.5.dp, color = apple.separator)
                    ProfileStatCell(
                        count = "${model.history.size}",
                        label = "观看历史",
                        modifier = Modifier.weight(1f).clickable { library("观看历史") }
                    )
                    VerticalDivider(Modifier.height(26.dp), thickness = 0.5.dp, color = apple.separator)
                    ProfileStatCell(
                        count = "${model.watchLater.entries.size}",
                        label = "稍后再看",
                        modifier = Modifier.weight(1f).clickable {
                            if (model.account == null) login() else library("稍后再看")
                        }
                    )
                }
            }
        }

        // Section: Local Library
        AppleGroupedSection(header = "本地记录") {
            AppleListRow(
                title = "我的收藏",
                leading = { AppleIconBadge(Icons.Rounded.Bookmark, apple.systemOrange) },
                trailingText = if (model.favorites.isEmpty()) "空" else "${model.favorites.size}",
                showChevron = true,
                onClick = { library("我的收藏") }
            )
            AppleInsetDivider(hasLeadingIcon = true)
            AppleListRow(
                title = "观看历史",
                subtitle = model.history.firstOrNull()?.title,
                leading = { AppleIconBadge(Icons.Rounded.History, apple.systemBlue) },
                trailingText = if (model.history.isEmpty()) "空" else "${model.history.size}",
                showChevron = true,
                onClick = { library("观看历史") }
            )
        }

        // Section: Account Cloud Library
        AppleGroupedSection(header = "账号资料库") {
            AppleListRow(
                title = "稍后再看",
                leading = { AppleIconBadge(Icons.Rounded.WatchLater, apple.systemIndigo) },
                showChevron = true,
                onClick = { if (model.account == null) login() else library("稍后再看") }
            )
            AppleInsetDivider(hasLeadingIcon = true)
            AppleListRow(
                title = "账号收藏夹",
                leading = { AppleIconBadge(Icons.Rounded.Folder, apple.systemYellow) },
                showChevron = true,
                onClick = { if (model.account == null) login() else library("账号收藏夹") }
            )
            AppleInsetDivider(hasLeadingIcon = true)
            AppleListRow(
                title = "已点赞的视频",
                leading = { AppleIconBadge(Icons.Rounded.ThumbUp, apple.systemPink) },
                showChevron = true,
                onClick = { if (model.account == null) login() else library("已点赞的视频") }
            )
            AppleInsetDivider(hasLeadingIcon = true)
            AppleListRow(
                title = "已投币的视频",
                leading = { AppleIconBadge(Icons.Rounded.Paid, apple.systemTeal) },
                showChevron = true,
                onClick = { if (model.account == null) login() else library("已投币的视频") }
            )
        }

        // Section: Preferences & Account Action
        AppleGroupedSection(header = "偏好设置") {
            val styleShort = when (parseUiStyle(model.uiStyle)) {
                UiStyle.Refined -> "液态玻璃"
                UiStyle.Liquid -> "Oolong"
                UiStyle.Classic -> "经典磨砂"
            }
            AppleListRow(
                title = "外观与播放设置",
                leading = { AppleIconBadge(Icons.Rounded.Settings, Color(0xFF8E8E93)) },
                trailingText = styleShort,
                showChevron = true,
                onClick = settings
            )
            if (model.account != null) {
                AppleInsetDivider(hasLeadingIcon = true)
                AppleListRow(
                    title = "退出登录",
                    leading = { AppleIconBadge(Icons.AutoMirrored.Rounded.Logout, apple.systemRed) },
                    destructive = true,
                    onClick = { confirmLogout = true }
                )
            }
        }

        model.accountError?.let {
            Text(it, color = apple.systemRed, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 8.dp))
        }

        Text(
            text = "BiliFlow ${BuildConfig.VERSION_NAME} · Apple HIG 重构版",
            style = MaterialTheme.typography.labelMedium,
            color = apple.tertiaryLabel,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp)
        )
    }

    if (confirmLogout) {
        AppleAlertDialog(
            title = "退出此账号？",
            message = "本地收藏和观看历史仍会保留在此设备上。",
            confirmLabel = "退出登录",
            destructive = true,
            onConfirm = {
                model.logout()
                confirmLogout = false
            },
            onDismiss = { confirmLogout = false }
        )
    }
}

@Composable
private fun ProfileStatCell(
    count: String,
    label: String,
    modifier: Modifier = Modifier
) {
    val apple = LocalAppleColors.current
    Column(
        modifier = modifier.padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = count,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.3).sp,
            color = apple.label
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 11.5.sp,
            color = apple.secondaryLabel
        )
    }
}
