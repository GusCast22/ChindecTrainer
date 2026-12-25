package com.chindec.trainer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chindec.trainer.R
import com.chindec.trainer.ble.LinkState
import com.chindec.trainer.ble.LinkStatus
import com.chindec.trainer.ui.LocalAppActions
import com.chindec.trainer.ui.LocalChrome
import com.chindec.trainer.ui.LocalNav
import com.chindec.trainer.ui.theme.AppTheme

@Composable
fun linkColor(status: LinkStatus): Color = when (status) {
    LinkStatus.RECEIVING -> AppTheme.colors.good
    LinkStatus.SCANNING, LinkStatus.IDLE -> AppTheme.colors.idle
    LinkStatus.STALE -> AppTheme.colors.warn
    else -> AppTheme.colors.bad
}

/**
 * Screen frame with the shared top bar (scale status pill + user switcher). Tab screens pass
 * [topLevel] = true: the bottom navigation bar then owns the system navigation-bar inset.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreenScaffold(
    title: String,
    modifier: Modifier = Modifier,
    topLevel: Boolean = true,
    onBack: (() -> Unit)? = null,
    showProfile: Boolean = true,
    actions: @Composable RowScope.() -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    containerColor: Color = MaterialTheme.colorScheme.background,
    content: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        modifier = modifier,
        containerColor = containerColor,
        contentColor = MaterialTheme.colorScheme.onBackground,
        contentWindowInsets = if (topLevel) WindowInsets(0, 0, 0, 0) else WindowInsets.navigationBars,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        title,
                        // Tabs get a big condensed title; inner screens a smaller one next to the back arrow.
                        style = if (topLevel) {
                            MaterialTheme.typography.headlineMedium
                        } else {
                            MaterialTheme.typography.titleLarge.copy(fontSize = 22.sp, lineHeight = 28.sp)
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                        }
                    }
                },
                actions = {
                    actions()
                    StatusPill()
                    if (showProfile) ProfileChip()
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = containerColor),
            )
        },
        bottomBar = bottomBar,
        content = content,
    )
}

/** Scale link indicator; tap opens the raw BLE inspector. */
@Composable
fun StatusPill() {
    val link = LocalChrome.current.link
    val nav = LocalNav.current
    val c = linkColor(link.status)
    Row(
        Modifier.padding(horizontal = 4.dp)
            .clip(RoundedCornerShape(50))
            .background(c.copy(alpha = 0.14f))
            .clickable { nav.openInspector() }
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).background(c, CircleShape))
        Spacer(Modifier.width(6.dp))
        Text(linkShort(link), style = MaterialTheme.typography.labelMedium, color = c, maxLines = 1)
    }
}

/** Active user + quick switch. */
@Composable
fun ProfileChip() {
    val chrome = LocalChrome.current
    val nav = LocalNav.current
    val active = chrome.active ?: return
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.padding(end = 8.dp)
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .clickable { open = true }
                .padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(24.dp).background(MaterialTheme.colorScheme.primary, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    active.name.trim().take(1).uppercase(),
                    color = MaterialTheme.colorScheme.onPrimary,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
            Text(
                active.name,
                modifier = Modifier.padding(start = 6.dp).widthIn(max = 96.dp),
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(Icons.Filled.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Text(
                stringResource(R.string.switch_user),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
            chrome.profiles.forEach { p ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(p.name)
                            Text(
                                stringResource(R.string.body_weight_value, fmt(p.bodyWeightKg, 1)),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    leadingIcon = {
                        if (p.id == active.id) Icon(Icons.Filled.Check, contentDescription = null) else Spacer(Modifier.size(24.dp))
                    },
                    onClick = {
                        open = false
                        nav.selectProfile(p.id)
                    },
                )
            }
            HorizontalDivider()
            DropdownMenuItem(
                text = { Text(stringResource(R.string.manage_users)) },
                onClick = {
                    open = false
                    nav.openSettings()
                },
            )
        }
    }
}

/**
 * Explains a scale problem with the matching fix (grant, turn Bluetooth on, location settings).
 * Hidden while readings arrive normally. [showSearching] also shows the "looking for the scale" hint.
 */
@Composable
fun ConnectionBanner(link: LinkState, modifier: Modifier = Modifier, showSearching: Boolean = true) {
    val actions = LocalAppActions.current
    val detail = linkDetail(link)
    when (link.status) {
        LinkStatus.RECEIVING -> if (detail != null) Banner(detail, modifier, BannerKind.WARN, title = linkTitle(link))
        LinkStatus.PERMISSION_MISSING -> Banner(
            detail ?: "", modifier, BannerKind.BAD, title = linkTitle(link),
            actionLabel = stringResource(R.string.action_grant), onAction = actions.requestPermissions,
        )
        LinkStatus.BLUETOOTH_OFF -> Banner(
            detail ?: "", modifier, BannerKind.BAD, title = linkTitle(link),
            actionLabel = stringResource(R.string.action_turn_on), onAction = actions.enableBluetooth,
        )
        LinkStatus.SCANNING -> if (showSearching || link.locationOff) {
            Banner(
                detail ?: "", modifier, if (link.locationOff) BannerKind.WARN else BannerKind.INFO, title = linkTitle(link),
                actionLabel = if (link.locationOff) stringResource(R.string.action_location) else null,
                onAction = if (link.locationOff) actions.openLocationSettings else null,
            )
        }
        LinkStatus.IDLE -> Unit
        else -> Banner(detail ?: "", modifier, if (link.status == LinkStatus.STALE) BannerKind.WARN else BannerKind.BAD, title = linkTitle(link))
    }
}
