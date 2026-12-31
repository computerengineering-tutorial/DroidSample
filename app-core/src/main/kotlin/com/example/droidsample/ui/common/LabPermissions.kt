package com.example.droidsample.ui.common

import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Security
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.example.droidsample.theme.DroidSpacing

/**
 * State holder for tracking and requesting a list of Android runtime permissions.
 *
 * @property missingPermissions Permissions from the requested set not currently granted.
 * @property allGranted True when every requested permission is granted.
 */
@Stable
class LabPermissionState(
    private val context: Context,
    private val permissions: List<String>,
    private val launcher: (Array<String>) -> Unit,
) {
    /** Currently missing runtime permissions. */
    var missingPermissions by mutableStateOf(computeMissing())
        private set

    /** True when all required permissions are granted. */
    val allGranted: Boolean
        get() = missingPermissions.isEmpty()

    /** Re-evaluates permission grant status from [ContextCompat.checkSelfPermission]. */
    fun refresh() {
        missingPermissions = computeMissing()
    }

    /** Launches the system permission prompt for all [permissions]. */
    fun launchRequest() {
        launcher(permissions.toTypedArray())
    }

    private fun computeMissing(): List<String> = permissions.filter { perm ->
        ContextCompat.checkSelfPermission(context, perm) != PackageManager.PERMISSION_GRANTED
    }
}

/**
 * Remembers a [LabPermissionState] bound to an [ActivityResultContracts.RequestMultiplePermissions] launcher.
 */
@Composable
fun rememberLabPermissionState(
    permissions: List<String>,
    onResult: (Map<String, Boolean>) -> Unit = {},
): LabPermissionState {
    val context = LocalContext.current
    var stateHolder by remember(context, permissions) { mutableStateOf<LabPermissionState?>(null) }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        stateHolder?.refresh()
        onResult(results)
    }

    val state = remember(context, permissions, launcher) {
        LabPermissionState(
            context = context,
            permissions = permissions,
            launcher = { perms -> launcher.launch(perms) },
        )
    }
    stateHolder = state
    return state
}

/**
 * Standardized banner shown when one or more permissions in [state] are not yet granted,
 * smoothly animating in and collapsing away once granted.
 */
@Composable
fun LabPermissionBanner(
    state: LabPermissionState,
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    optional: Boolean = false,
    actionLabel: String = "Grant",
) {
    var lastMissing by remember { mutableStateOf(state.missingPermissions) }
    if (state.missingPermissions.isNotEmpty()) {
        lastMissing = state.missingPermissions
    }

    AnimatedVisibility(
        visible = !state.allGranted,
        enter = expandVertically(
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow,
            ),
        ) + fadeIn(animationSpec = tween(220)),
        exit = shrinkVertically(
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow,
            ),
        ) + fadeOut(animationSpec = tween(180)),
    ) {
        val missingNote = if (lastMissing.isNotEmpty()) {
            "\nMissing: ${lastMissing.joinToString { it.substringAfterLast('.') }}"
        } else {
            ""
        }
        LabBanner(
            title = title,
            message = "$description$missingNote",
            tone = if (optional) LabTone.WARNING else LabTone.ERROR,
            icon = if (optional) Icons.Default.Security else Icons.Default.Lock,
            actionLabel = actionLabel,
            onAction = { state.launchRequest() },
            modifier = modifier.padding(horizontal = DroidSpacing.lg, vertical = DroidSpacing.sm),
        )
    }
}
