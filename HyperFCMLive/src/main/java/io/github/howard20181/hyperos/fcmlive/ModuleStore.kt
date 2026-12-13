package io.github.howard20181.hyperos.fcmlive

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.libxposed.service.HookedTarget
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel

internal data class Policy(
    val manual: Set<String> = emptySet(),
    val auto: Boolean = false,
    val removeGms: Boolean = false,
) {
    fun enabled(app: AppItem) = app.id in manual || auto && app.fcm
    fun toggle(app: AppItem): Policy {
        if (auto && app.fcm) return this
        return copy(manual = if (app.id in manual) manual - app.id else manual + app.id)
    }
}

internal enum class Activation(val title: Int) {
    Checking(R.string.checking_module),
    Offline(R.string.inactive),
    Connected(R.string.connected),
    Inactive(R.string.inactive),
    Partial(R.string.partial),
    Restart(R.string.restart),
    Active(R.string.active),
}

internal data class Framework(
    val api: Int? = null,
    val version: String? = null,
    val status: Activation = Activation.Offline,
)

internal fun activation(targets: Map<String, Boolean>): Activation {
    val system = targets["system_server"] ?: targets["system"]
    val power = targets["com.miui.powerkeeper"]
    val running = listOfNotNull(system, power)
    return when {
        running.any { !it } -> Activation.Restart
        running.size == 2 -> Activation.Active
        running.isEmpty() -> Activation.Inactive
        else -> Activation.Partial
    }
}

private fun XposedService.inspect(): Framework {
    val name = runCatching {
        frameworkVersion.trim().removePrefix("LSPosed").trim().ifBlank { null }
    }.getOrNull()
    val build = runCatching { frameworkVersionCode }.getOrNull()?.takeIf { it > 0 }
    val version = when {
        build == null -> name
        name == null -> build.toString()
        "($build)" in name -> name
        else -> "$name ($build)"
    }
    val apiVersion = runCatching { this.apiVersion }.getOrNull()
        ?: return Framework(version = version, status = Activation.Connected)
    val status = if (apiVersion >= 102) {
        runCatching {
            activation(runningTargets.associate { it.processName to (it.state == HookedTarget.State.UP_TO_DATE) })
        }.getOrNull()
    } else null
    return Framework(apiVersion, version, status ?: Activation.Connected)
}

// The helper has a single process-wide listener. Never retain an Activity here.
internal class ModuleStore(
    private val context: Context,
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) :
    XposedServiceHelper.OnServiceListener {
    var framework by mutableStateOf(Framework(status = Activation.Checking))
        private set
    var policy by mutableStateOf<Policy?>(null)
        private set
    var readError by mutableStateOf(false)
        private set
    val messages = Channel<Int>(Channel.CONFLATED)

    private var service: XposedService? = null
    private var confirmed = Policy()
    private var wakeRevision = 0L
    private var gmsRevision = 0L
    private val operations = Channel<suspend () -> Unit>(Channel.UNLIMITED)

    init {
        // Await each IPC including its completion before reading on a new binding.
        scope.launch { for (operation in operations) operation() }
        try {
            XposedServiceHelper.registerListener(this)
        } catch (_: RuntimeException) {
            framework = Framework()
        }
        // A disabled module may never receive a binder. This deadline only
        // resolves an absent service and never delays a real result.
        if (service == null && framework.status == Activation.Checking) scope.launch {
            delay(1500)
            if (service == null && framework.status == Activation.Checking) framework = Framework()
        }
    }

    override fun onServiceBind(service: XposedService) {
        scope.launch {
            this@ModuleStore.service = service
            framework = Framework(status = Activation.Checking)
            policy = null
            refresh()
        }
    }

    override fun onServiceDied(service: XposedService) {
        scope.launch {
            if (this@ModuleStore.service !== service) return@launch
            this@ModuleStore.service = null
            framework = Framework()
            policy = null
            readError = false
        }
    }

    fun refresh() {
        val bound = service ?: return
        readError = false
        operations.trySend {
            if (service !== bound) return@trySend
            val info = withContext(io) { bound.inspect() }
            if (service !== bound) return@trySend
            framework = info
            if (policy != null) return@trySend
            val loaded = withContext(io) {
                runCatching {
                    val prefs = bound.getRemotePreferences(Prefs.GROUP_CONFIG)
                    Policy(Prefs.readAllowlist(prefs), Prefs.readAutoFcm(prefs), Prefs.readRemoveGmsRestrictions(prefs))
                }.getOrNull()
            }
            if (service === bound) {
                readError = loaded == null
                if (loaded != null) confirmed = loaded
                policy = loaded
            }
        }
    }

    fun toggle(app: AppItem) = edit { it.toggle(app) }
    fun automatic(enabled: Boolean) = edit { it.copy(auto = enabled) }
    fun removeGms(enabled: Boolean) = edit { it.copy(removeGms = enabled) }
    fun selectAll(apps: List<AppItem>) = edit { p ->
        p.copy(manual = p.manual + apps.filter { it.fcm }.map { it.id })
    }
    fun clear() = edit { Policy(removeGms = it.removeGms) }

    private fun edit(change: (Policy) -> Policy) {
        val bound = service ?: return
        val before = policy ?: return
        val next = change(before)
        if (next == before) return
        policy = next
        // GMS and wake policy are distinct commits and roll back independently.
        val gms = before.removeGms != next.removeGms
        val revision = if (gms) ++gmsRevision else ++wakeRevision
        operations.trySend {
            if (bound !== service) return@trySend
            val saved = withContext(io) {
                runCatching {
                    val prefs: SharedPreferences = bound.getRemotePreferences(Prefs.GROUP_CONFIG)
                    if (gms) Prefs.writeRemoveGmsRestrictions(prefs, next.removeGms)
                    else Prefs.writePolicy(context, prefs, next.manual, next.auto)
                }.getOrDefault(false)
            }
            if (bound !== service) return@trySend
            fun applyPart(to: Policy, from: Policy) =
                if (gms) to.copy(removeGms = from.removeGms)
                else to.copy(manual = from.manual, auto = from.auto)
            if (saved) confirmed = applyPart(confirmed, next)
            if (revision == (if (gms) gmsRevision else wakeRevision)) {
                if (!saved) {
                    policy = policy?.let { applyPart(it, confirmed) }
                    messages.trySend(R.string.save_failed)
                } else if (gms) messages.trySend(R.string.gms_restart_required)
            }
        }
    }
}
