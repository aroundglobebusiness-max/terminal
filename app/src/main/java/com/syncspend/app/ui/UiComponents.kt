package com.syncspend.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.CurrencyRupee
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.syncspend.app.ui.theme.AppCard
import com.syncspend.app.ui.theme.AppBlue
import com.syncspend.app.ui.theme.AppDivider
import com.syncspend.app.ui.theme.AppSecondary

@Composable
fun FloatingTabBar(currentTab: RootTab, onTabSelected: (RootTab) -> Unit, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier
            .padding(horizontal = 24.dp, vertical = 20.dp)
            .shadow(16.dp, RoundedCornerShape(999.dp), spotColor = Color(0x1F000000)),
        color = Color.White,
        shape = RoundedCornerShape(999.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(RootTab.Home, RootTab.Reimburse).forEach { tab ->
                BottomTabItem(tab = tab, selected = tab == currentTab, modifier = Modifier.weight(1f)) { onTabSelected(tab) }
            }
            Spacer(modifier = Modifier.size(64.dp))
            listOf(RootTab.Roll, RootTab.Cards).forEach { tab ->
                BottomTabItem(tab = tab, selected = tab == currentTab, modifier = Modifier.weight(1f)) { onTabSelected(tab) }
            }
        }
    }
}

@Composable
private fun BottomTabItem(tab: RootTab, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val icon = when (tab) {
        RootTab.Home -> Icons.Default.Home
        RootTab.Reimburse -> Icons.Default.Autorenew
        RootTab.Roll -> Icons.Default.CurrencyRupee
        RootTab.Cards -> Icons.Default.CreditCard
        RootTab.Settings -> Icons.Default.Home
    }
    Column(
        modifier = modifier
            .noRippleClickable(onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(icon, contentDescription = tab.title, tint = if (selected) AppBlue else AppSecondary, modifier = Modifier.size(22.dp))
        Text(
            text = tab.title,
            color = if (selected) AppBlue else AppSecondary,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            fontSize = 10.sp
        )
    }
}

@Composable
fun SolidCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = modifier,
        color = Color.White,
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, Color(0xFFF1F3F5))
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 20.dp), content = content)
    }
}

@Composable
fun GlassCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = modifier.shadow(8.dp, RoundedCornerShape(24.dp), spotColor = Color(0x1F000000)),
        color = Color.White.copy(alpha = 0.98f),
        shape = RoundedCornerShape(24.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 20.dp), content = content)
    }
}

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(modifier = modifier.height(60.dp).noRippleClickable(onClick), color = AppBlue, shape = RoundedCornerShape(999.dp)) {
        Box(contentAlignment = Alignment.Center) {
            Text(text, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
    }
}

@Composable
fun OutlineButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        modifier = modifier.height(60.dp).noRippleClickable(onClick),
        color = Color(0xFFF1F3F5),
        shape = RoundedCornerShape(999.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(text, color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
    }
}

@Composable
fun SectionHeader(title: String) {
    Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
fun SummaryChip(title: String, value: String, color: Color, modifier: Modifier = Modifier) {
    SolidCard(modifier = modifier) {
        Text(title, color = color, fontSize = 12.sp)
        Text(value, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun SettingsTextField(label: String, value: String, onValueChange: (String) -> Unit, visualTransformation: VisualTransformation = VisualTransformation.None) {
    androidx.compose.foundation.text.BasicTextField(
        value = value,
        onValueChange = onValueChange,
        visualTransformation = visualTransformation,
        textStyle = androidx.compose.ui.text.TextStyle(color = Color.Black, fontSize = 15.sp),
        decorationBox = { inner ->
            SolidCard {
                Text(label, color = AppSecondary, fontSize = 13.sp)
                inner()
            }
        }
    )
}

@Composable
fun OutlinedValueField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailing: @Composable (() -> Unit)? = null
) {
    androidx.compose.foundation.text.BasicTextField(
        value = value,
        onValueChange = onValueChange,
        visualTransformation = visualTransformation,
        textStyle = androidx.compose.ui.text.TextStyle(color = Color.Black, fontSize = 16.sp, fontWeight = FontWeight.Medium),
        decorationBox = { inner ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFFF5F7FA), RoundedCornerShape(18.dp))
                    .padding(horizontal = 20.dp, vertical = 16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(label, color = AppSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    inner()
                }
                trailing?.invoke()
            }
        }
    )
}

@Composable
fun SmallCircleButton(label: String, onClick: () -> Unit) {
    Surface(modifier = Modifier.wrapContentWidth().noRippleClickable(onClick), color = Color.White, shape = RoundedCornerShape(999.dp), border = BorderStroke(0.5.dp, AppDivider)) {
        Text(label, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
    }
}

fun Modifier.noRippleClickable(onClick: () -> Unit): Modifier = composed {
    clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null,
        onClick = onClick
    )
}
