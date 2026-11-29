package com.nekroz.meowsub.ui.editor

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.nekroz.meowsub.data.translate.LocalNetwork

/**
 * Returns `access(url, then)`: when [url] is on the local network and the app lacks the
 * permission for it, asks for it first; [then] runs either way (a refused request then fails
 * with a message saying why).
 */
@Composable
fun rememberLocalNetworkAccess(): (url: String, then: () -> Unit) -> Unit {
    val context = LocalContext.current
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        val then = pending
        pending = null
        then?.invoke()
    }
    return remember(context, launcher) {
        { url, then ->
            if (LocalNetwork.isBlocked(context, url)) {
                pending = then
                launcher.launch(LocalNetwork.PERMISSION)
            } else {
                then()
            }
        }
    }
}
