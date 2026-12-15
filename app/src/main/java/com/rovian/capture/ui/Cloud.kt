package com.rovian.capture.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.rovian.capture.account.Backup
import com.rovian.capture.account.RovianUser
import com.rovian.capture.account.Vale
import com.rovian.capture.account.ValeMe
import com.rovian.capture.design.BlackPill
import com.rovian.capture.design.CircleButton
import com.rovian.capture.design.Grow
import com.rovian.capture.design.Rovian
import com.rovian.capture.design.TwoTone
import com.rovian.capture.design.quietClick
import com.rovian.capture.design.press
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.width

/** What the Vale screen shows. Everything here comes from your Rovian ID and Vale; nothing is made up. */
data class CloudView(
    val user: RovianUser?,
    val me: ValeMe?,
    val onPhone: Int,
    val backedUp: Int,
    val elsewhere: Int,
    val backup: Backup,
    val listed: Boolean,
    val message: String?,
    /** Back up new photos by itself. */
    val auto: Boolean = true,
    /** Also on mobile data. */
    val mobileData: Boolean = false,
)

/** Vale: back up this phone's photos with your Rovian ID and see the ones from your other devices. */
@Composable
fun CloudScreen(v: CloudView, onBack: () -> Unit, onSignIn: () -> Unit, onSignOut: () -> Unit, onBackUp: () -> Unit, onStop: () -> Unit, onOpenElsewhere: () -> Unit,
                onAuto: (Boolean) -> Unit = {}, onMobileData: (Boolean) -> Unit = {}) {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxSize().background(Rovian.canvasBrush).verticalScroll(rememberScrollState()).statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp)) {
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            CircleButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", size = 52.dp, onClick = onBack)
            Grow()
            if (v.user != null) Text("Sign out", style = Rovian.label.copy(color = Rovian.OrangeDeep), modifier = Modifier.quietClick(onSignOut).padding(10.dp))
        }
        Spacer(Modifier.height(22.dp))
        TwoTone("Vale,", "every photo, on every device.", style = Rovian.title)
        Spacer(Modifier.height(10.dp))
        Text("Vale is Rovian's cloud storage. Back up here, sign in with the same Rovian ID anywhere, and your photos are there too.",
            style = Rovian.body.copy(color = Rovian.Muted))
        Spacer(Modifier.height(22.dp))

        AnimatedContent(v.user == null, transitionSpec = {
            (fadeIn(spring(stiffness = 500f)) + scaleIn(spring(dampingRatio = 0.86f, stiffness = 420f), initialScale = 0.96f)) togetherWith fadeOut(spring(stiffness = 700f))
        }, label = "signed") { out ->
            if (out) Column(Modifier.fillMaxWidth().clip(Rovian.TileShape).background(Color.White).padding(20.dp)) {
                Text("Rovian ID", style = Rovian.small.copy(color = Rovian.Muted))
                Spacer(Modifier.height(4.dp))
                Text("Sign in once with your Rovian ID. Capture never sees your password: you sign in on Rovian's own page.", style = Rovian.body.copy(color = Rovian.Ink))
                Spacer(Modifier.height(16.dp))
                BlackPill("Sign in with Rovian ID", Modifier.fillMaxWidth(), onClick = onSignIn)
            } else Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                v.user?.let { u ->
                    Row(Modifier.fillMaxWidth().clip(Rovian.TileShape).background(Color.White).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(46.dp).clip(CircleShape).background(Rovian.warmBrush), contentAlignment = Alignment.Center) {
                            Text(u.name.take(1).uppercase(), style = Rovian.label.copy(color = Color.White))
                        }
                        Column(Modifier.padding(start = 14.dp)) {
                            Text(u.name, style = Rovian.label.copy(color = Rovian.Ink))
                            if (u.email.isNotBlank()) Text(u.email, style = Rovian.small.copy(color = Rovian.Muted))
                        }
                    }
                }
                Storage(v.me)
                BackupTile(v, onBackUp, onStop)
                Column(Modifier.fillMaxWidth().clip(Rovian.TileShape).background(Color.White).padding(horizontal = 18.dp, vertical = 6.dp)) {
                    ToggleRow("Back up automatically", "New photos go to Vale's Capture folder on their own, sorted by month.", v.auto, onAuto)
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Rovian.Line))
                    ToggleRow("Use mobile data", if (v.mobileData) "Backs up on Wi-Fi and mobile data." else "Waits for Wi-Fi.", v.mobileData, onMobileData)
                }
                if (v.elsewhere > 0) Row(Modifier.fillMaxWidth().clip(Rovian.TileShape).background(Color.White).quietClick(onOpenElsewhere).padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("From your other devices", style = Rovian.small.copy(color = Rovian.Muted))
                        Text("${v.elsewhere} in Vale, not on this phone", style = Rovian.label.copy(color = Rovian.Ink))
                    }
                    Text("Open", style = Rovian.label.copy(color = Rovian.OrangeDeep))
                }
                BlackPill("Open Vale on the web", Modifier.fillMaxWidth(), white = true, icon = Icons.Rounded.OpenInNew) {
                    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Vale.WEB)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }
            }
        }
        v.message?.let {
            Spacer(Modifier.height(14.dp))
            Text(it, style = Rovian.small.copy(color = Rovian.OrangeDeep))
        }
        Spacer(Modifier.height(40.dp))
    }
}

@Composable
private fun Storage(me: ValeMe?) {
    Column(Modifier.fillMaxWidth().clip(Rovian.TileShape).background(Color.White).padding(18.dp)) {
        Text("Vale storage", style = Rovian.small.copy(color = Rovian.Muted))
        if (me == null) Text("Checking…", style = Rovian.label.copy(color = Rovian.Ink))
        else {
            Text("${Vale.human(me.usedBytes)} of ${Vale.human(me.quotaBytes)} used", style = Rovian.label.copy(color = Rovian.Ink))
            Spacer(Modifier.height(12.dp))
            Bar(if (me.quotaBytes > 0) me.usedBytes.toFloat() / me.quotaBytes else 0f)
        }
    }
}

@Composable
private fun BackupTile(v: CloudView, onBackUp: () -> Unit, onStop: () -> Unit) {
    val b = v.backup
    Column(Modifier.fillMaxWidth().clip(Rovian.TileShape).background(Color.White).padding(18.dp)) {
        Text("This phone", style = Rovian.small.copy(color = Rovian.Muted))
        val head = when {
            !v.listed -> "Checking what's already in Vale…"
            b is Backup.Working -> "Backing up ${b.done + 1} of ${b.total}"
            v.onPhone == 0 -> "No photos on this phone yet"
            v.backedUp >= v.onPhone -> "All ${v.onPhone} backed up"
            else -> "${v.backedUp} of ${v.onPhone} backed up"
        }
        Text(head, style = Rovian.label.copy(color = Rovian.Ink))
        Spacer(Modifier.height(12.dp))
        val k = when (b) {
            is Backup.Working -> if (b.total > 0) (v.backedUp.toFloat() + b.part) / v.onPhone.coerceAtLeast(1) else 0f
            else -> if (v.onPhone > 0) v.backedUp.toFloat() / v.onPhone else 0f
        }
        Bar(k)
        val note = when (b) {
            is Backup.Working -> "Carries on if you leave Capture; you'll see its progress in your notifications."
            is Backup.Finished -> if (b.failed > 0) "Sent ${b.sent}. ${b.failed} couldn't be sent; they'll be tried again next time." else if (b.sent > 0) "Sent ${b.sent}." else null
            is Backup.Stopped -> b.message
            Backup.Idle -> null
        }
        note?.let { Text(it, style = Rovian.small.copy(color = if (b is Backup.Stopped) Rovian.OrangeDeep else Rovian.Muted), modifier = Modifier.padding(top = 10.dp)) }
        Spacer(Modifier.height(14.dp))
        if (b is Backup.Working) SoftPill("Pause backup", Icons.Rounded.Pause, onClick = onStop)
        else if (v.listed && v.backedUp < v.onPhone) BlackPill("Back up ${v.onPhone - v.backedUp} to Vale", Modifier.fillMaxWidth(), icon = Icons.Rounded.CloudUpload, onClick = onBackUp)
    }
}

/** A rounded bar that eases to its value. */
@Composable
fun Bar(k: Float) {
    val shown by animateFloatAsState(k.coerceIn(0f, 1f), spring(dampingRatio = 0.9f, stiffness = 120f), label = "bar")
    Box(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(Rovian.Blush)) {
        if (shown > 0f) Box(Modifier.fillMaxHeight().fillMaxWidth(shown.coerceAtLeast(0.02f)).clip(CircleShape)
            .background(Brush.horizontalGradient(listOf(Color(0xFFEFA25F), Rovian.Orange))))
    }
}

/** A quiet pill for a second action inside a white tile: the canvas colour, so it still reads as a button. */
@Composable
private fun SoftPill(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector? = null, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier.fillMaxWidth().height(54.dp).press(onClick).clip(CircleShape).background(Rovian.Canvas).padding(horizontal = 26.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        Text(text, style = Rovian.label.copy(color = Rovian.Ink, fontSize = 16.sp))
        if (icon != null) { Spacer(Modifier.width(10.dp)); androidx.compose.material3.Icon(icon, null, tint = Rovian.Ink, modifier = Modifier.size(18.dp)) }
    }
}

/** A setting with a pill switch that slides. */
@Composable
private fun ToggleRow(title: String, detail: String, on: Boolean, onChange: (Boolean) -> Unit) {
    val k by animateFloatAsState(if (on) 1f else 0f, spring(dampingRatio = 0.72f, stiffness = 520f), label = "toggle")
    Row(Modifier.fillMaxWidth().quietClick { onChange(!on) }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = Rovian.label.copy(color = Rovian.Ink))
            Text(detail, style = Rovian.small.copy(color = Rovian.Muted))
        }
        Box(Modifier.size(width = 52.dp, height = 32.dp).clip(CircleShape)
            .background(androidx.compose.ui.graphics.lerp(Rovian.Blush, Rovian.Orange, k)).padding(4.dp)) {
            Box(Modifier.graphicsLayer { translationX = k * 20.dp.toPx() }.size(24.dp).clip(CircleShape).background(Color.White))
        }
    }
}
