package io.github.howard20181.hyperos.fcmlive

import android.content.Context
import io.github.libxposed.service.HookedTarget
import io.github.libxposed.service.XposedService
import kotlinx.coroutines.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.*
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ModuleStoreTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val service = mock(XposedService::class.java)
    private val app = AppItem("com.example", "Mail", true, 1, 2)
    private val context get() = RuntimeEnvironment.getApplication()
    private val prefs get() = context.getSharedPreferences("remote", Context.MODE_PRIVATE)
    private lateinit var module: ModuleStore

    @Before fun setup() {
        module = ModuleStore(context, scope, Dispatchers.Unconfined)
        `when`(service.getRemotePreferences(Prefs.GROUP_CONFIG)).thenReturn(prefs)
        `when`(service.apiVersion).thenReturn(101)
    }

    @After fun stop() = scope.cancel()

    @Test fun initialStateIsNeutralUntilServiceIsKnown() {
        assertEquals(Activation.Checking, module.framework.status)
        `when`(service.frameworkVersion).thenReturn("LSPosed 1.10.2")
        module.onServiceBind(service)
        assertEquals("1.10.2", module.framework.version)
        module.onServiceDied(service)
        assertEquals(Activation.Offline, module.framework.status)
    }

    @Test fun frameworkBuildIsNotDuplicatedAndAnUnavailableCodeKeepsTheVersion() {
        `when`(service.frameworkVersion).thenReturn("LSPosed 1.10.2 (7972)", "1.10.2")
        `when`(service.frameworkVersionCode).thenReturn(7972L).thenThrow(IllegalStateException())
        module.onServiceBind(service)
        assertEquals("1.10.2 (7972)", module.framework.version)
        module.refresh()
        assertEquals("1.10.2", module.framework.version)
        assertEquals(101, module.framework.api)
    }

    @Test fun readBeforeWriteAndNoWritesAfterDeath() {
        module.toggle(app)
        assertNull(module.policy)
        module.onServiceBind(service)
        verify(service, never()).runningTargets
        assertEquals(Activation.Connected, module.framework.status)
        module.toggle(app)
        module.onServiceDied(service)
        module.toggle(app)
        assertNull(module.policy)
        assertEquals(setOf(app.id), Prefs.readAllowlist(prefs))
    }

    @Test fun runningProcessCheckIsOnlyUsedOnModernFrameworks() {
        `when`(service.apiVersion).thenReturn(102)
        val processes = listOf("system_server", "com.miui.powerkeeper").map { process ->
            mock(HookedTarget::class.java).also {
                `when`(it.processName).thenReturn(process)
                `when`(it.state).thenReturn(HookedTarget.State.UP_TO_DATE)
            }
        }
        `when`(service.runningTargets).thenReturn(processes)
        module.onServiceBind(service)
        assertEquals(Activation.Active, module.framework.status)
        `when`(service.runningTargets).thenThrow(UnsupportedOperationException())
        module.refresh()
        assertEquals(Activation.Connected, module.framework.status)
    }

    @Test fun failedReadThenRetry() {
        `when`(service.getRemotePreferences(Prefs.GROUP_CONFIG))
            .thenThrow(IllegalStateException()).thenReturn(prefs)
        module.onServiceBind(service)
        assertTrue(module.readError)
        assertNull(module.policy)
        module.refresh()
        assertFalse(module.readError)
        assertEquals(Policy(), module.policy)
    }

    @Test fun failedWritesRestoreLastConfirmedSelectionAndGmsSetting() {
        module.onServiceBind(service)
        module.toggle(app)
        module.removeGms(true)
        `when`(service.getRemotePreferences(Prefs.GROUP_CONFIG)).thenThrow(IllegalStateException())
        module.clear()
        module.removeGms(false)
        assertEquals(Policy(setOf(app.id), removeGms = true), module.policy)
        assertEquals(R.string.save_failed, module.messages.tryReceive().getOrNull())
    }

    @Test fun bulkChangesKeepGmsIndependent() {
        module.onServiceBind(service)
        val legacy = app.copy(id = "com.other", fcm = false)
        module.toggle(legacy)
        module.selectAll(listOf(app, legacy))
        assertEquals(setOf(app.id, legacy.id), Prefs.readAllowlist(prefs))
        module.automatic(true)
        module.removeGms(true)
        module.clear()
        assertTrue(Prefs.readAllowlist(prefs).isEmpty())
        assertFalse(Prefs.readAutoFcm(prefs))
        assertTrue(Prefs.readRemoveGmsRestrictions(prefs))
    }
}
