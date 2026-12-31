package com.example.droidsample

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.droidsample.crash.CrashManager
import com.example.droidsample.crash.CrashReportActivity
import com.example.droidsample.theme.DroidSampleTheme
import com.example.droidsample.theme.DroidThemeConfig

/**
 * Main entrance activity for DroidSample.
 * Configures edge-to-edge window insets, Material 3 theming, hosts [MainNavigation],
 * and surfaces any pending crash log from the previous session as a copyable AlertDialog.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DroidThemeConfig.loadSaved(this)
        enableEdgeToEdge()
        val initialPendingCrash = CrashManager.consumePendingCrashReport(this)
        setContent {
            DroidSampleTheme {
                var pendingCrash by remember { mutableStateOf(initialPendingCrash) }
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    MainNavigation()

                    pendingCrash?.let { report ->
                        AlertDialog(
                            onDismissRequest = { pendingCrash = null },
                            title = { Text("Previous Crash Log") },
                            text = {
                                Column(
                                    modifier = Modifier
                                        .heightIn(max = 320.dp)
                                        .verticalScroll(rememberScrollState())
                                ) {
                                    Text(
                                        text = "Pichhli baar app crash hui thi — full log niche hai:",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    SelectionContainer {
                                        Text(
                                            text = report,
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 10.sp,
                                            lineHeight = 14.sp
                                        )
                                    }
                                }
                            },
                            confirmButton = {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    TextButton(onClick = {
                                        startActivity(Intent(this@MainActivity, CrashReportActivity::class.java))
                                        pendingCrash = null
                                    }) {
                                        Text("Full Screen")
                                    }
                                    TextButton(onClick = {
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_SUBJECT, "DroidSample Crash Log")
                                            putExtra(Intent.EXTRA_TEXT, report)
                                        }
                                        runCatching {
                                            startActivity(Intent.createChooser(shareIntent, "Share Crash Log"))
                                        }
                                    }) {
                                        Text("Share")
                                    }
                                    TextButton(onClick = {
                                        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        cm?.setPrimaryClip(ClipData.newPlainText("DroidSample Crash Log", report))
                                        Toast.makeText(this@MainActivity, "Crash log copied", Toast.LENGTH_SHORT).show()
                                    }) {
                                        Text("Copy")
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}
