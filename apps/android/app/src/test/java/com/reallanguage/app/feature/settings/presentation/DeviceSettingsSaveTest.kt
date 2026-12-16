package com.reallanguage.app.feature.settings.presentation

import com.reallanguage.app.MainDispatcherRule
import com.reallanguage.app.core.app.DeskLanguage
import com.reallanguage.app.core.app.EntryPreferences
import com.reallanguage.app.core.app.defaultPracticeCounts
import com.reallanguage.app.feature.settings.domain.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DeviceSettingsSaveTest {
    @get:Rule val dispatcher = MainDispatcherRule()
    private val entry = EntryPreferences(DeskLanguage.ENGLISH, quickRecord = true)
    private val practice = defaultPracticeCounts + ("LR-03" to 3) + ("LR-08" to 0)

    private class Storage : SubsequentSettingsRepository {
        var counts = defaultPracticeCounts
        var preferences = EntryPreferences()
        val writes = mutableListOf<String>()
        var conflict = false
        var failEntry = false
        var failRead = false
        override suspend fun load() = SubsequentSettingsLoadResult.Ready(InitialSettingsDraft(formalityLevel = 2))
        override suspend fun save(settings: InitialSettingsDraft, commandId: String): SubsequentSettingsSaveResult {
            writes += "remote"
            return if (conflict) SubsequentSettingsSaveResult.Conflict else SubsequentSettingsSaveResult.Saved
        }

        fun editor() = SubsequentSettingsViewModel(this, "edit", deviceStore = DeviceSettingsStore(
            initialEntry = preferences,
            loadPractice = { check(!failRead); counts },
            savePractice = { writes += "practice"; counts = it },
            saveEntry = { writes += "entry"; check(!failEntry); preferences = it },
        ))

        suspend fun chooseScope(editor: SubsequentSettingsViewModel): SettingsEffectScopeViewModel {
            editor.onAction(SubsequentSettingsAction.FormalityChanged(4))
            editor.onAction(SubsequentSettingsAction.SaveRequested)
            val proposed = editor.effects.first() as SubsequentSettingsEffect.OpenEffectScope
            assertTrue(writes.isEmpty())
            return SettingsEffectScopeViewModel(
                proposed.original, proposed.proposed, SettingsSourceContext.NoCurrentContent,
                SettingsEffectRepository {
                    writes += "scope"
                    if (conflict) SettingsEffectApplyResult.Conflict else SettingsEffectApplyResult.Applied
                }, "scope", saveDevice = editor.pendingDeviceSave(),
            )
        }
    }

    private fun edit(vm: SubsequentSettingsViewModel) {
        vm.changeEntry(entry)
        vm.changePractice("LR-03", 3)
        vm.changePractice("LR-08", 0)
        vm.changePractice("LR-09", 4) // Invalid count must not be persisted.
        assertEquals(practice, vm.deviceDraft.value.practice)
    }

    @Test fun cancellingScopeKeepsBothDraftsAndDiscardingThemDoesNotWrite() = runTest {
        val store = Storage()
        val vm = store.editor()
        advanceUntilIdle()
        edit(vm)
        val scope = store.chooseScope(vm)
        scope.onAction(SettingsEffectScopeAction.CancelRequested)
        assertEquals(SettingsEffectScopeEffect.ReturnToSettings, scope.effects.first())
        vm.onScopeReturned(scope.uiState.value)
        vm.onEntryVisible()
        assertEquals(practice, vm.deviceDraft.value.practice)
        assertEquals(entry, vm.deviceDraft.value.entry)
        assertEquals(4, vm.uiState.value.draft?.formalityLevel)
        vm.onAction(SubsequentSettingsAction.ReturnRequested)
        assertEquals(SubsequentSettingsEffect.OpenHome, vm.effects.first())
        val reopened = store.editor()
        advanceUntilIdle()
        assertEquals(defaultPracticeCounts, reopened.deviceDraft.value.practice)
        assertEquals(EntryPreferences(), reopened.deviceDraft.value.entry)
        assertTrue(store.writes.isEmpty())
    }

    @Test fun conflictsBlockDeviceWritesWithAndWithoutScopeConfirmation() = runTest {
        for (withScope in listOf(false, true)) {
            val store = Storage().apply { conflict = true }
            val vm = store.editor()
            advanceUntilIdle()
            edit(vm)
            if (withScope) {
                val scope = store.chooseScope(vm)
                scope.onAction(SettingsEffectScopeAction.NextContentRequested)
                advanceUntilIdle()
                vm.onScopeReturned(scope.uiState.value)
                vm.onEntryVisible()
            } else {
                vm.onAction(SubsequentSettingsAction.SpeechSpeedChanged(4))
                vm.onAction(SubsequentSettingsAction.SaveRequested)
                advanceUntilIdle()
            }
            assertEquals(SubsequentSettingsError.VERSION_CONFLICT, vm.uiState.value.error)
            vm.onAction(SubsequentSettingsAction.SaveRequested)
            advanceUntilIdle()
            assertEquals(listOf(if (withScope) "scope" else "remote"), store.writes)
            assertTrue(vm.deviceDraft.value.changed)
        }
    }

    @Test fun retryAfterScopeFailureDoesNotResubmitAcknowledgedSettingsOrPractice() = runTest {
        for (backToEditor in listOf(false, true)) {
            val store = Storage().apply { failEntry = true }
            val vm = store.editor()
            advanceUntilIdle()
            edit(vm)
            val scope = store.chooseScope(vm)
            repeat(2) { scope.onAction(SettingsEffectScopeAction.NextContentRequested) }
            advanceUntilIdle()
            assertEquals(SettingsEffectScopeError.APPLY_FAILED, scope.uiState.value.error)
            assertTrue(scope.uiState.value.saveProgress!!.partiallySaved)
            assertEquals(listOf("scope", "practice", "entry"), store.writes)
            store.failEntry = false
            if (backToEditor) {
                scope.onAction(SettingsEffectScopeAction.CancelRequested)
                assertEquals(SettingsEffectScopeEffect.ReturnToSettings, scope.effects.first())
                vm.onScopeReturned(scope.uiState.value)
                vm.onEntryVisible()
                assertFalse(vm.uiState.value.changed)
                assertTrue(vm.deviceDraft.value.changed)
                assertEquals(SubsequentSettingsError.SAVE_FAILED, vm.uiState.value.error)
                vm.onAction(SubsequentSettingsAction.SaveRequested)
                assertEquals(SubsequentSettingsEffect.OpenHome, vm.effects.first())
            } else {
                scope.onAction(SettingsEffectScopeAction.RetryRequested)
                assertEquals(SettingsEffectScopeEffect.OpenHome, scope.effects.first())
            }
            assertEquals(listOf("scope", "practice", "entry", "entry"), store.writes)
            assertEquals(practice, store.counts)
            assertEquals(entry, store.preferences)
            assertFalse(vm.deviceDraft.value.changed)
        }
    }

    @Test fun practiceReadRetryPreservesEntryAndDeviceOnlySaveNeverSendsAnHttpCommand() = runTest {
        val store = Storage().apply { failRead = true }
        val vm = store.editor()
        advanceUntilIdle()
        assertTrue(vm.deviceDraft.value.practiceLoadFailed)
        vm.changeEntry(entry)
        vm.changePractice("LR-03", 3)
        assertNull(vm.deviceDraft.value.practice)
        store.failRead = false
        vm.retryPractice()
        advanceUntilIdle()
        assertEquals(entry, vm.deviceDraft.value.entry)
        assertEquals(defaultPracticeCounts, vm.deviceDraft.value.practice)
        edit(vm)
        repeat(2) { vm.onAction(SubsequentSettingsAction.SaveRequested) }
        advanceUntilIdle()
        assertEquals(SubsequentSettingsEffect.OpenHome, vm.effects.first())
        assertEquals(listOf("practice", "entry"), store.writes)
        assertFalse(vm.deviceDraft.value.changed)
    }
}
