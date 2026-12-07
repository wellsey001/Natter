package com.wellsey.natter.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wellsey.natter.R
import com.wellsey.natter.ui.components.GlassBackground
import com.wellsey.natter.ui.components.Palette
import com.wellsey.natter.ui.components.glass

@Composable
fun SetupScreen(
    isDefault: Boolean,
    hasPerms: Boolean,
    onMakeDefault: () -> Unit,
    onPermissions: () -> Unit,
    onSkip: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    GlassBackground {
        Column(
            Modifier.fillMaxSize().systemBarsPadding().padding(24.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                Modifier.size(72.dp).clip(RoundedCornerShape(24.dp)).background(Palette.Mint),
                contentAlignment = Alignment.Center
            ) {
                // The app icon's "n", shown 1:1 so it matches the launcher icon
                Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.requiredSize(108.dp))
            }
            Spacer(Modifier.height(20.dp))
            Text("Natter", color = Color.White, fontSize = 44.sp, fontWeight = FontWeight.Bold)
            Text("A friendlier phone app.", color = Palette.Dim, fontSize = 17.sp)
            Spacer(Modifier.height(36.dp))
            Step(
                1, "Make Natter your phone app",
                "Calls ring in Natter, and it can block numbers.",
                done = isDefault, action = "Set as default", onClick = onMakeDefault
            )
            Spacer(Modifier.height(12.dp))
            Step(
                2, "Allow contacts and calls",
                "To show your contacts and recent calls, and to ring people.",
                done = hasPerms, action = "Allow", onClick = onPermissions
            )
            Spacer(Modifier.height(24.dp))
            if (!isDefault) {
                Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    Text("Not now", color = Palette.Dim, modifier = Modifier.clickable(onClick = onSkip).padding(vertical = 8.dp))
                    Text("Open default apps", color = Palette.Dim, modifier = Modifier.clickable(onClick = onOpenSettings).padding(vertical = 8.dp))
                }
            }
        }
    }
}

@Composable
private fun Step(n: Int, title: String, body: String, done: Boolean, action: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().glass().padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(32.dp).clip(CircleShape).background(if (done) Palette.Mint else Color.White.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            if (done) Icon(Icons.Rounded.Check, null, tint = Palette.Ink, modifier = Modifier.size(18.dp))
            else Text("$n", color = Color.White, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            Text(body, color = Palette.Dim, fontSize = 13.sp)
        }
        if (!done) {
            Spacer(Modifier.width(10.dp))
            Text(
                action, color = Palette.Ink, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(Palette.Mint)
                    .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp)
            )
        }
    }
}
