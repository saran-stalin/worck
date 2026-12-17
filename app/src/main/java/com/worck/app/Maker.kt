package com.worck.app

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

const val MAKER_PAGE = "https://www.instagram.com/ssharan.27"

/** Opens the Instagram app when it is installed, or the browser. */
private fun openInstagram(context: Context) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(MAKER_PAGE)))
    } catch (_: ActivityNotFoundException) {
        // No app on this phone can open a web page.
    }
}

/** The easter egg. A touch anywhere opens Instagram. Back closes it. */
@Composable
fun MakerScreen() {
    val context = LocalContext.current
    Box(
        Modifier.fillMaxSize()
            .clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = "Open Instagram") { openInstagram(context) }
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(Modifier.fillMaxWidth().glass(32.dp).padding(horizontal = 28.dp, vertical = 34.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Image(painterResource(R.drawable.maker), null, Modifier.size(132.dp).clip(CircleShape))
            Text("@ssharan.27", style = display(28.sp), modifier = Modifier.padding(top = 18.dp))
            Text("The editor who made Worck", style = smallStyle)
            Text(
                buildAnnotatedString {
                    append("I edit other people’s best moments. ")
                    withStyle(SpanStyle(color = Theme.softRed)) { append("Mine are still rendering 💀") }
                },
                style = display(23.sp).copy(lineHeight = 31.sp), modifier = Modifier.padding(top = 26.dp)
            )
        }
    }
}
