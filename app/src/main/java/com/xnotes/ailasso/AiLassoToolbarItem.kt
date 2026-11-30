package com.xnotes.ailasso

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.background
import com.xnotes.core.tools.Tool
import com.xnotes.ui.CardDivider
import com.xnotes.ui.MenuCard
import com.xnotes.ui.MenuGroup
import com.xnotes.ui.MenuSwitch
import com.xnotes.ui.ToolMenu
import com.xnotes.ui.ToolbarIcon
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.toComposeColor

/** What the glide circle of the bar is keyed on while the AI tool is the armed one. */
internal const val AI_LASSO_GLIDE_KEY = "ai_lasso"

/**
 * The toolbar's AI-lasso button. It arms the lasso tool in AI mode (the lasso gesture is xnotes' own; the end of the
 * gesture hands the strokes to [AiLasso]); tapping it again while armed opens the mode menu, as every configurable
 * tool does. A small badge shows the mode's number. The result and model dialogs are composed here too.
 */
@Composable
internal fun AiLassoToolbarItem(tool: Tool, selectLasso: () -> Unit, shortcut: String? = null) {
    AiLasso.init(LocalContext.current)
    val armedFlag by AiLasso.armed.collectAsState()
    val mode by AiLasso.mode.collectAsState()
    val armed = armedFlag && tool == Tool.LASSO
    var menuOpen by remember { mutableStateOf(false) }
    // Any other tool taking over (a pen, pan...) ends AI mode; the lasso tool alone keeps it.
    LaunchedEffect(tool) { if (tool != Tool.LASSO) AiLasso.setArmed(false) }

    Box {
        ToolbarIcon(
            AiLasso.icon(),
            stringResource(com.xnotes.ailasso.R.string.tool_ai_lasso),
            active = armed,
            glideKey = AI_LASSO_GLIDE_KEY,
            hint = if (armed) stringResource(com.xnotes.R.string.tip_tap_for_settings) else null,
            shortcut = shortcut,
        ) {
            if (armed) {
                menuOpen = true
            } else {
                selectLasso()
                AiLasso.setArmed(true)
                AiLasso.onButton()
            }
        }
        ModeBadge(mode, Modifier.align(Alignment.BottomEnd))
        if (menuOpen) AiLassoModeMenu { menuOpen = false }
    }
    AiLassoDialogs()
}

/** The mode's number in a small disc on the button's corner. */
@Composable
private fun ModeBadge(mode: AiMode, modifier: Modifier) {
    val palette = LocalPalette.current
    Box(
        modifier.padding(end = 4.dp, bottom = 4.dp).size(12.dp).clip(CircleShape).background(palette.accent.toComposeColor()),
        contentAlignment = Alignment.Center,
    ) {
        Text((mode.ordinal + 1).toString(), color = palette.bg.toComposeColor(), fontSize = 8.sp, fontWeight = FontWeight.Bold)
    }
}

/** The mode menu: the three modes (unfinished ones disabled), and in debug builds the fake-recogniser switch. */
@Composable
private fun AiLassoModeMenu(onDismiss: () -> Unit) {
    val mode by AiLasso.mode.collectAsState()
    val fake by AiLasso.useFake.collectAsState()
    ToolMenu(stringResource(com.xnotes.ailasso.R.string.ai_mode_title), onDismiss) {
        val groups = buildList<MenuGroup> {
            AiMode.entries.forEach { m -> add { ModeRow(m, m == mode) { AiLasso.selectMode(m) } } }
        }
        MenuCard(groups)
        if (AiLasso.isDebug) {
            MenuCard(listOf({ MenuSwitch(stringResource(com.xnotes.ailasso.R.string.ai_use_fake), fake) { AiLasso.setUseFake(it) } }))
        }
    }
}

@Composable
private fun ModeRow(mode: AiMode, selected: Boolean, onSelect: () -> Unit) {
    val palette = LocalPalette.current
    val label = stringResource(
        when (mode) {
            AiMode.CONTINUOUS -> com.xnotes.ailasso.R.string.ai_mode_continuous
            AiMode.LASSO_BACKGROUND -> com.xnotes.ailasso.R.string.ai_mode_lasso_background
            AiMode.LASSO_INK -> com.xnotes.ailasso.R.string.ai_mode_lasso_ink
        },
    )
    Row(
        Modifier.fillMaxWidth().height(48.dp).clickable(enabled = mode.implemented, role = Role.RadioButton, onClick = onSelect).padding(start = 6.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null, enabled = mode.implemented, modifier = Modifier.padding(start = 8.dp, end = 8.dp))
        Column(Modifier.weight(1f)) {
            Text("${mode.ordinal + 1}  $label", color = (if (mode.implemented) palette.text else palette.disabled).toComposeColor(), fontSize = 14.sp)
            if (!mode.implemented) {
                Text(stringResource(com.xnotes.ailasso.R.string.ai_mode_coming_soon), color = palette.disabled.toComposeColor(), fontSize = 11.sp)
            }
        }
    }
}
