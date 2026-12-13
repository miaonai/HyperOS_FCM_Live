package io.github.howard20181.hyperos.fcmlive

import android.app.Application
import android.content.*
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.luminance
import androidx.core.content.edit
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.*
import top.yukonga.miuix.kmp.theme.*

class ManagerApplication : Application() {
    internal val manager by lazy { Manager(this) }
}

internal class Manager(private val app: Application) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val prefs = app.getSharedPreferences("ui_settings", Context.MODE_PRIVATE)
    val module = ModuleStore(app, scope)
    val catalog = AppCatalog(app, scope)
    val updates = Updates(app, scope)
    var ui by mutableStateOf(Appearance.load(prefs))
        private set
    var device by mutableStateOf<String?>(null)
        private set
    var os by mutableStateOf<String?>(null)
        private set

    init {
        scope.launch { device = withContext(Dispatchers.IO) { marketName() } }
        scope.launch { os = withContext(Dispatchers.IO) { hyperOsVersion() } }
        val packages = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                catalog.reload(force = true)
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addDataScheme("package")
        }
        // Both actions are protected system broadcasts on older releases.
        if (Build.VERSION.SDK_INT >= 33) app.registerReceiver(packages, filter, Context.RECEIVER_NOT_EXPORTED)
        else app.registerReceiver(packages, filter)
    }

    fun configure(next: Appearance) {
        if (ui.channel != next.channel) {
            if (updates.busy) return
            updates.reset()
        }
        next.save(prefs)
        ui = next
    }

    fun onStart() {
        catalog.reload()
        module.refresh()
        val key = "lastCheck_" + ui.channel.name
        val elapsed = System.currentTimeMillis() - prefs.getLong(key, 0)
        if (ui.autoUpdate && elapsed !in 0L until 86_400_000L && !updates.busy &&
            updates.step !in listOf(Step.Install, Step.Download)) {
            prefs.edit { putLong(key, System.currentTimeMillis()) }
            updates.check(ui.channel, automatic = true)
        }
    }
}

class MainActivity : ComponentActivity() {
    private val manager get() = (application as ManagerApplication).manager
    private val permission = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (packageManager.canRequestPackageInstalls()) install()
        else manager.module.messages.trySend(R.string.install_permission)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val model = manager
        setContent {
            val mode = model.ui.mode
            val controller = remember(mode) {
                ThemeController(when (mode) {
                    1 -> ColorSchemeMode.Light
                    2 -> ColorSchemeMode.Dark
                    else -> ColorSchemeMode.System
                })
            }
            MiuixTheme(controller = controller) {
                val light = MiuixTheme.colorScheme.surface.luminance() > 0.5f
                SideEffect {
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = light
                        isAppearanceLightNavigationBars = light
                    }
                }
                BackHandler(enabled = !model.ui.predictive) {
                    if (!moveTaskToBack(true)) finish()
                }
                ManagerUi(model, ::open, ::update)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        manager.onStart()
    }

    private fun open(action: External) {
        when (action) {
            External.Diagnostics -> launchExternal(Intent().setClassName(
                "com.google.android.gms", "com.google.android.gms.gcm.GcmDiagnostics"
            ), R.string.diagnostics_unavailable)
            is External.GitHub -> launchExternal(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/${action.path}")))
        }
    }

    private fun launchExternal(intent: Intent, error: Int = R.string.open_failed) {
        try {
            startActivity(intent)
        } catch (_: RuntimeException) {
            manager.module.messages.trySend(error)
        }
    }

    private fun update() {
        val updates = manager.updates
        when (updates.step) {
            Step.Download -> updates.download()
            Step.Install -> if (packageManager.canRequestPackageInstalls()) install() else {
                try {
                    permission.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
                } catch (_: RuntimeException) {
                    manager.module.messages.trySend(R.string.install_permission)
                }
            }
            else -> updates.check(manager.ui.channel)
        }
    }

    private fun install() {
        lifecycleScope.launch { manager.updates.installer()?.let { launchExternal(it) } }
    }
}

internal sealed interface External {
    data object Diagnostics : External
    data class GitHub(val path: String) : External
}
