package org.frknkrc44.hma_oss.data

import icu.nullptr.hidemyapplist.common.JsonConfig
import icu.nullptr.hidemyapplist.common.JsonConfig.AppConfig
import icu.nullptr.hidemyapplist.common.settings_presets.ReplacementItem
import org.frknkrc44.hma_oss.data.AppConfigEdits.alsoHide
import org.frknkrc44.hma_oss.data.AppConfigEdits.alwaysShow
import org.frknkrc44.hma_oss.data.AppConfigEdits.materializeProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigRepositoryTest {

    private val adb = ReplacementItem("adb_enabled", "0")
    private val devOptions = ReplacementItem("development_settings_enabled", "0")

    private fun bankingBody() = AppConfig(
        applyTemplates = mutableSetOf(HIDE_ROOT),
        applyPresets = mutableSetOf("root_apps"),
        extraAppList = mutableSetOf("com.hidden.extra"),
    )

    private fun fixture() = JsonConfig(
        templates = mutableMapOf(
            HIDE_ROOT to JsonConfig.Template(false, setOf("com.magisk", "com.lsposed")),
            ALLOW_BANK to JsonConfig.Template(true, setOf("com.bank.helper")),
        ),
        settingsTemplates = mutableMapOf(DEV to JsonConfig.SettingsTemplate(mutableSetOf(adb))),
        profiles = mutableMapOf(BANKING to bankingBody()),
        scope = mutableMapOf(
            APP_B to AppConfig(
                applyTemplates = mutableSetOf(HIDE_ROOT),
                applySettingTemplates = mutableSetOf(DEV),
                extraAppList = mutableSetOf("com.hidden"),
                extraOppositeAppList = mutableSetOf("com.shown"),
            ),
            APP_W to AppConfig(useWhitelist = true, applyTemplates = mutableSetOf(ALLOW_BANK)),
            BANK1 to materializeProfile(BANKING, bankingBody()),
            BANK2 to materializeProfile(BANKING, bankingBody()),
        ),
    )

    private class Env(initial: JsonConfig, writable: () -> Boolean = { true }) {
        val store = FakeConfigStore(initial)
        val repo = ConfigRepository(
            store = store,
            appPresetNames = { setOf("root_apps", "xposed_modules") },
            settingsPresetNames = { setOf("hide_dev_options") },
            isWritable = writable,
        )
        val before: JsonConfig = store.read()

        /** Expected stored config: [before] with [edit] applied. */
        fun expect(edit: JsonConfig.() -> Unit): JsonConfig = JsonConfig.parse(before.toString()).apply(edit)
    }

    private fun env(initial: JsonConfig = fixture(), writable: () -> Boolean = { true }) = Env(initial, writable)

    private fun <T> EditResult<T>.success(): EditResult.Success<T> {
        assertTrue("expected success but was $this", this is EditResult.Success)
        return this as EditResult.Success<T>
    }

    private fun assertStored(env: Env, expected: JsonConfig) {
        assertEquals(expected, env.store.read())
        assertEquals(expected, env.repo.config.value)
    }

    // region Apps

    @Test
    fun `restrict creates a copy of the defaults and skips restricted apps`() {
        val defaults = AppConfig(useWhitelist = true, applyPresets = mutableSetOf("root_apps"))
        val env = env(fixture().apply { defaultConfig = defaults })

        val result = env.repo.restrict(listOf(NEW_APP, APP_B)).success()

        assertEquals(BulkChange(setOf(NEW_APP), setOf(APP_B)), result.value)
        assertStored(env, env.expect { scope[NEW_APP] = defaults.copy(applyPresets = mutableSetOf("root_apps")) })
        assertNotSame(env.repo.config.value.defaultConfig, env.repo.config.value.scope[NEW_APP])
    }

    @Test
    fun `restrict materializes a linked default from the current profile body`() {
        val staleDefaults = AppConfig(profile = BANKING)
        val env = env(fixture().apply { defaultConfig = staleDefaults })

        env.repo.restrict(NEW_APP).success()

        assertEquals(materializeProfile(BANKING, bankingBody()), env.repo.config.value.scope[NEW_APP])
    }

    @Test
    fun `restrict without changes neither saves nor records undo`() {
        val env = env()

        val result = env.repo.restrict(APP_B).success()

        assertFalse(result.changed)
        assertEquals(0, env.store.writes)
        assertFalse(env.repo.canUndo.value)
    }

    @Test
    fun `unrestrict removes configs`() {
        val env = env()

        val result = env.repo.unrestrict(listOf(APP_B, NEW_APP)).success()

        assertEquals(BulkChange(setOf(APP_B), setOf(NEW_APP)), result.value)
        assertStored(env, env.expect { scope.remove(APP_B) })
    }

    @Test
    fun `setAppConfig stores a copy and rejects missing profiles`() {
        val env = env()
        val cfg = AppConfig(hideInstallationSource = true)

        env.repo.setAppConfig(NEW_APP, cfg).success()
        cfg.hideInstallationSource = false

        assertStored(env, env.expect { scope[NEW_APP] = AppConfig(hideInstallationSource = true) })
        assertEquals(
            ConfigError.NotFound(ConfigObjectKind.PROFILE, "Missing"),
            env.repo.setAppConfig(NEW_APP, AppConfig(profile = "Missing")).errorOrNull(),
        )
    }

    @Test
    fun `previewSetMode reports consequences without saving`() {
        val env = env()

        val preview = env.repo.previewSetMode(APP_B, useWhitelist = true).success().value

        assertEquals(ModeChange(APP_B, true, setOf(HIDE_ROOT), alsoHideCount = 1, alwaysShowCount = 1), preview)
        assertTrue(preview.needsConfirmation)
        assertEquals(0, env.store.writes)
        assertEquals(
            ConfigError.NotRestricted(NEW_APP),
            env.repo.previewSetMode(NEW_APP, true).errorOrNull(),
        )
    }

    @Test
    fun `setMode drops incompatible lists and swaps extra lists keeping their meaning`() {
        val env = env()
        val oldHide = env.before.scope.getValue(APP_B).alsoHide

        val result = env.repo.setMode(APP_B, useWhitelist = true).success()

        assertEquals(setOf(HIDE_ROOT), result.value.removedLists)
        assertStored(env, env.expect {
            scope.getValue(APP_B).apply {
                useWhitelist = true
                applyTemplates.clear()
                extraAppList = mutableSetOf("com.shown")
                extraOppositeAppList = mutableSetOf("com.hidden")
            }
        })
        assertEquals(oldHide, env.repo.config.value.scope.getValue(APP_B).alsoHide)
    }

    @Test
    fun `setMode on a linked app detaches it`() {
        val env = env()

        val result = env.repo.setMode(BANK1, useWhitelist = true).success()

        assertEquals(setOf(BANK1), result.detachedFromProfile)
        assertNull(env.repo.config.value.scope.getValue(BANK1).profile)
        assertEquals(BANKING, env.repo.config.value.scope.getValue(BANK2).profile)
    }

    @Test
    fun `addLists applies compatible lists, reports the rest and creates configs in the lists mode`() {
        val env = env()

        val result = env.repo.addLists(listOf(APP_B, APP_W, NEW_APP), listOf(ALLOW_BANK)).success().value

        assertEquals(mapOf(APP_B to setOf(ALLOW_BANK)), result.incompatible)
        assertEquals(setOf(NEW_APP), result.created)
        assertEquals(mapOf(NEW_APP to setOf(ALLOW_BANK)), result.added)
        assertStored(env, env.expect {
            scope[NEW_APP] = AppConfig(useWhitelist = true, applyTemplates = mutableSetOf(ALLOW_BANK))
        })
        assertEquals(
            ConfigError.NotFound(ConfigObjectKind.LIST, "nope"),
            env.repo.addLists(listOf(APP_B), listOf("nope")).errorOrNull(),
        )
    }

    @Test
    fun `removeList removes one applied list`() {
        val env = env()

        assertTrue(env.repo.removeList(APP_B, HIDE_ROOT).success().value)
        assertStored(env, env.expect { scope.getValue(APP_B).applyTemplates.remove(HIDE_ROOT) })
        assertEquals(ConfigError.NotRestricted(NEW_APP), env.repo.removeList(NEW_APP, HIDE_ROOT).errorOrNull())
    }

    @Test
    fun `setExtraLists maps by mode`() {
        val env = env()

        env.repo.setExtraLists(APP_B, alsoHide = setOf("h"), alwaysShow = setOf("s")).success()
        env.repo.setExtraLists(APP_W, alsoHide = setOf("h"), alwaysShow = setOf("s")).success()

        assertStored(env, env.expect {
            scope.getValue(APP_B).apply {
                extraAppList = mutableSetOf("h")
                extraOppositeAppList = mutableSetOf("s")
            }
            scope.getValue(APP_W).apply {
                extraAppList = mutableSetOf("s")
                extraOppositeAppList = mutableSetOf("h")
            }
        })
    }

    @Test
    fun `setExtraLists rejects packages in both lists`() {
        val env = env()

        val error = env.repo.setExtraLists(APP_B, setOf("a", "b"), setOf("b")).errorOrNull()

        assertEquals(ConfigError.ConflictingExtraLists(setOf("b")), error)
        assertEquals(0, env.store.writes)
    }

    @Test
    fun `presets and setting overrides are validated and stored`() {
        val env = env()

        assertEquals(
            ConfigError.NotFound(ConfigObjectKind.SMART_LIST, "unknown"),
            env.repo.setPresets(APP_B, listOf("unknown")).errorOrNull(),
        )
        assertEquals(
            ConfigError.NotFound(ConfigObjectKind.SETTINGS_PRESET, "unknown"),
            env.repo.setSettingsPresets(APP_B, listOf("unknown")).errorOrNull(),
        )
        assertEquals(
            ConfigError.NotFound(ConfigObjectKind.SETTINGS_TEMPLATE, "unknown"),
            env.repo.setSettingTemplates(APP_B, listOf("unknown")).errorOrNull(),
        )

        env.repo.setPresets(APP_B, listOf("xposed_modules")).success()
        env.repo.setSettingsPresets(APP_B, listOf("hide_dev_options")).success()
        env.repo.setSettingTemplates(APP_B, emptyList()).success()
        env.repo.setExtraSettings(APP_B, listOf(devOptions)).success()

        assertStored(env, env.expect {
            scope.getValue(APP_B).apply {
                applyPresets = mutableSetOf("xposed_modules")
                applySettingsPresets = mutableSetOf("hide_dev_options")
                applySettingTemplates = mutableSetOf()
                extraSettings = JsonConfig.SettingsTemplate(mutableSetOf(devOptions))
            }
        })
    }

    @Test
    fun `editApp applies a transform`() {
        val env = env()

        env.repo.editApp(APP_B) { it.excludeVoldIsolation = true }.success()

        assertStored(env, env.expect { scope.getValue(APP_B).excludeVoldIsolation = true })
    }

    @Test
    fun `defaults and ignored packages`() {
        val env = env()

        env.repo.setDefaultConfig(AppConfig(profile = BANKING)).success()
        env.repo.setIgnoredPackagesForPresets(listOf("com.ignored")).success()

        assertStored(env, env.expect {
            defaultConfig = materializeProfile(BANKING, bankingBody())
            ignoredPackagesForPresets.add("com.ignored")
        })

        env.repo.setDefaultConfig(null).success()
        assertNull(env.repo.config.value.defaultConfig)
    }

    // endregion

    // region Copy setup

    @Test
    fun `previewCopySetup counts new and restricted targets`() {
        val env = env()

        val preview = env.repo.previewCopySetup(APP_B, listOf(APP_B, APP_W, BANK1, NEW_APP)).success().value

        assertEquals(CopyPreview(setOf(NEW_APP), setOf(APP_W, BANK1), setOf(BANK1)), preview)
        assertEquals(ConfigError.NotRestricted(NEW_APP), env.repo.previewCopySetup(NEW_APP, listOf(APP_B)).errorOrNull())
    }

    @Test
    fun `copySetup MERGE unions by meaning and keeps target values`() {
        val source = AppConfig(
            applyTemplates = mutableSetOf(HIDE_ROOT),
            applyPresets = mutableSetOf("root_apps"),
            applySettingTemplates = mutableSetOf(DEV),
            extraSettings = JsonConfig.SettingsTemplate(mutableSetOf(adb, devOptions)),
            extraAppList = mutableSetOf("src.hide", "conflict"),
            extraOppositeAppList = mutableSetOf("src.show"),
            restrictedZygotePermissions = listOf(1, 2),
            hideInstallationSource = true,
        )
        val target = AppConfig(
            useWhitelist = true,
            applyTemplates = mutableSetOf(ALLOW_BANK),
            extraSettings = JsonConfig.SettingsTemplate(mutableSetOf(ReplacementItem("adb_enabled", "1"))),
            extraAppList = mutableSetOf("conflict"),
            restrictedZygotePermissions = listOf(2, 3),
        )
        val env = env(fixture().apply {
            scope[APP_B] = source
            scope[APP_W] = target
        })

        val result = env.repo.copySetup(APP_B, listOf(APP_W, NEW_APP), CopyMode.MERGE).success().value

        assertEquals(CopyChange(setOf(NEW_APP), setOf(APP_W), mapOf(APP_W to setOf(HIDE_ROOT))), result)
        val merged = env.repo.config.value.scope.getValue(APP_W)
        assertTrue(merged.useWhitelist)
        assertFalse(merged.hideInstallationSource)
        assertEquals(setOf(ALLOW_BANK), merged.applyTemplates)
        assertEquals(setOf("root_apps"), merged.applyPresets)
        assertEquals(setOf(DEV), merged.applySettingTemplates)
        assertEquals(setOf("src.hide"), merged.alsoHide)
        assertEquals(setOf("conflict", "src.show"), merged.alwaysShow)
        assertEquals(setOf(ReplacementItem("adb_enabled", "1"), devOptions), merged.extraSettings.settingsList)
        assertEquals(listOf(2, 3, 1), merged.restrictedZygotePermissions)
        assertEquals(source, env.repo.config.value.scope[NEW_APP])
    }

    @Test
    fun `copySetup REPLACE writes independent copies including the profile link`() {
        val env = env()

        env.repo.copySetup(BANK1, listOf(APP_B, APP_W), CopyMode.REPLACE).success()

        val scope = env.repo.config.value.scope
        assertEquals(scope[BANK1], scope[APP_B])
        assertEquals(scope[BANK1], scope[APP_W])
        assertNotSame(scope[APP_B], scope[APP_W])
        assertNotSame(scope.getValue(APP_B).applyTemplates, scope.getValue(APP_W).applyTemplates)
        assertEquals(BANKING, scope.getValue(APP_W).profile)
    }

    @Test
    fun `copySetup MERGE into a linked target detaches it when the setup changes`() {
        val env = env()

        val result = env.repo.copySetup(APP_B, listOf(BANK1), CopyMode.MERGE).success()

        assertEquals(setOf(BANK1), result.detachedFromProfile)
        assertFalse(env.repo.isOutOfSync(BANK1))
    }

    @Test
    fun `previewApplySetup counts new, restricted and linked apps`() {
        val env = env()

        val preview = env.repo.previewApplySetup(listOf(NEW_APP, APP_B, BANK1, NEW_APP))

        assertEquals(CopyPreview(setOf(NEW_APP), setOf(APP_B, BANK1), setOf(BANK1)), preview)
    }

    @Test
    fun `applySetup MERGE restricts new apps with a copy and merges into restricted ones`() {
        val setup = AppConfig(
            applyTemplates = mutableSetOf(HIDE_ROOT),
            applyPresets = mutableSetOf("root_apps"),
            extraAppList = mutableSetOf("draft.hide"),
        )
        val env = env()

        val result = env.repo.applySetup(setup, listOf(NEW_APP, APP_W, BANK1), CopyMode.MERGE).success()

        assertEquals(CopyChange(setOf(NEW_APP), setOf(APP_W, BANK1), mapOf(APP_W to setOf(HIDE_ROOT))), result.value)
        val scope = env.repo.config.value.scope
        assertEquals(setup, scope[NEW_APP])
        // Show-only app keeps its mode and lists; "Also hide" keeps its meaning
        assertEquals(setOf(ALLOW_BANK), scope.getValue(APP_W).applyTemplates)
        assertEquals(setOf("root_apps"), scope.getValue(APP_W).applyPresets)
        assertEquals(setOf("draft.hide"), scope.getValue(APP_W).alsoHide)
        // The linked app changed, so it is unlinked and reported
        assertEquals(setOf(BANK1), result.detachedFromProfile)
        assertNull(scope.getValue(BANK1).profile)
        assertEquals(setOf("com.hidden.extra", "draft.hide"), scope.getValue(BANK1).alsoHide)
        // The draft passed in is never stored by reference
        setup.applyTemplates.add(ALLOW_BANK)
        assertFalse(ALLOW_BANK in env.repo.config.value.scope.getValue(NEW_APP).applyTemplates)
    }

    @Test
    fun `applySetup REPLACE overwrites restricted apps and reports lost profile links`() {
        val setup = AppConfig(useWhitelist = true, applyTemplates = mutableSetOf(ALLOW_BANK))
        val env = env()

        val result = env.repo.applySetup(setup, listOf(APP_B, BANK1), CopyMode.REPLACE).success()

        assertEquals(CopyChange(setOf(APP_B, BANK1), emptySet(), emptyMap()), result.value)
        assertEquals(setOf(BANK1), result.detachedFromProfile)
        assertStored(env, env.expect {
            scope[APP_B] = setup.copy(applyTemplates = mutableSetOf(ALLOW_BANK))
            scope[BANK1] = setup.copy(applyTemplates = mutableSetOf(ALLOW_BANK))
        })
    }

    @Test
    fun `applySetup is a single undo step and rejects missing profiles and read-only`() {
        val env = env()

        env.repo.applySetup(AppConfig(applyPresets = mutableSetOf("root_apps")), listOf(NEW_APP, APP_B, APP_W)).success()
        assertEquals(1, env.store.writes)
        env.repo.undo().success()
        assertStored(env, env.before)
        assertFalse(env.repo.canUndo.value)

        assertEquals(
            ConfigError.NotFound(ConfigObjectKind.PROFILE, "gone"),
            env.repo.applySetup(AppConfig(profile = "gone"), listOf(NEW_APP)).errorOrNull(),
        )
        val readOnly = Env(fixture(), writable = { false })
        assertEquals(ConfigError.ReadOnly, readOnly.repo.applySetup(AppConfig(), listOf(NEW_APP)).errorOrNull())
        assertEquals(0, readOnly.store.writes)
    }

    @Test
    fun `applySetup without changes neither saves nor records undo`() {
        val env = env()
        val current = env.repo.config.value.scope.getValue(APP_W)

        val result = env.repo.applySetup(current, listOf(APP_W), CopyMode.MERGE).success()

        assertFalse(result.changed)
        assertEquals(0, env.store.writes)
    }

    // endregion

    // region Lists

    @Test
    fun `list names are validated`() {
        val env = env()

        assertEquals(ConfigError.BlankName, env.repo.validateListName("  "))
        assertEquals(ConfigError.DuplicateName(HIDE_ROOT), env.repo.validateListName(" $HIDE_ROOT "))
        assertNull(env.repo.validateListName(HIDE_ROOT, currentName = HIDE_ROOT))
        assertEquals(ConfigError.BlankName, env.repo.createList("", false, setOf("x")).errorOrNull())
        assertEquals(ConfigError.DuplicateName(HIDE_ROOT), env.repo.createList(HIDE_ROOT, false, setOf("x")).errorOrNull())
        assertEquals(ConfigError.DuplicateName(ALLOW_BANK), env.repo.renameList(HIDE_ROOT, ALLOW_BANK).errorOrNull())
        assertEquals(0, env.store.writes)
    }

    @Test
    fun `empty lists are never persisted`() {
        val env = env()

        assertEquals(ConfigError.EmptyMembers("New"), env.repo.createList("New", false, emptyList()).errorOrNull())
        assertEquals(ConfigError.EmptyMembers(HIDE_ROOT), env.repo.setListMembers(HIDE_ROOT, emptyList()).errorOrNull())
        assertEquals(0, env.store.writes)
        assertEquals(env.before, env.store.read())
    }

    @Test
    fun `createList trims the name and stores members`() {
        val env = env()

        assertEquals("New", env.repo.createList(" New ", true, listOf("a", "b")).success().value)
        assertStored(env, env.expect { templates["New"] = JsonConfig.Template(true, setOf("a", "b")) })
    }

    @Test
    fun `renameList updates apps, profiles and defaults`() {
        val env = env(fixture().apply { defaultConfig = AppConfig(applyTemplates = mutableSetOf(HIDE_ROOT)) })

        env.repo.renameList(HIDE_ROOT, "Root").success()

        assertStored(env, env.expect {
            templates["Root"] = templates.remove(HIDE_ROOT)!!
            (scope.values + profiles.values + listOfNotNull(defaultConfig)).forEach {
                if (it.applyTemplates.remove(HIDE_ROOT)) it.applyTemplates.add("Root")
            }
        })
        assertEquals(listOf(ALLOW_BANK, "Root").toSet(), env.repo.config.value.templates.keys)
    }

    @Test
    fun `duplicateList copies members only`() {
        val env = env()

        env.repo.duplicateList(HIDE_ROOT, "Copy").success()

        assertStored(env, env.expect { templates["Copy"] = templates.getValue(HIDE_ROOT) })
        assertTrue(env.repo.listUsage("Copy").apps.isEmpty())
    }

    @Test
    fun `deleteList removes references and reports usage`() {
        val env = env()

        val usage = env.repo.deleteList(HIDE_ROOT).success().value

        assertEquals(Usage(setOf(APP_B, BANK1, BANK2), setOf(BANKING), false), usage)
        assertStored(env, env.expect {
            templates.remove(HIDE_ROOT)
            (scope.values + profiles.values).forEach { it.applyTemplates.remove(HIDE_ROOT) }
        })
        // Linked apps and the profile body changed together, so they stay in sync
        assertTrue(env.repo.outOfSyncApps().isEmpty())
    }

    @Test
    fun `setListMembers replaces members`() {
        val env = env()

        env.repo.setListMembers(HIDE_ROOT, listOf("com.magisk")).success()

        assertStored(env, env.expect { templates[HIDE_ROOT] = JsonConfig.Template(false, setOf("com.magisk")) })
    }

    @Test
    fun `setListUsers adds, removes, creates and reports incompatible apps`() {
        val env = env(fixture().apply { defaultConfig = AppConfig(applyPresets = mutableSetOf("root_apps")) })

        val result = env.repo.setListUsers(ALLOW_BANK, listOf(APP_B, NEW_APP)).success().value

        assertEquals(UsersChange(setOf(NEW_APP), setOf(APP_W), setOf(NEW_APP), setOf(APP_B)), result)
        assertStored(env, env.expect {
            scope.getValue(APP_W).applyTemplates.remove(ALLOW_BANK)
            scope[NEW_APP] = AppConfig(
                useWhitelist = true,
                applyPresets = mutableSetOf("root_apps"),
                applyTemplates = mutableSetOf(ALLOW_BANK),
            )
        })
        assertEquals(Usage(setOf(NEW_APP)), env.repo.listUsage(ALLOW_BANK))
    }

    // endregion

    // region Setting overrides

    @Test
    fun `settings templates CRUD and users`() {
        val env = env()

        assertEquals(ConfigError.EmptyMembers("S"), env.repo.createSettingsTemplate("S", emptyList()).errorOrNull())
        assertEquals(ConfigError.DuplicateName(DEV), env.repo.validateSettingsTemplateName(DEV))
        env.repo.createSettingsTemplate("S", listOf(devOptions)).success()
        env.repo.duplicateSettingsTemplate("S", "S2").success()
        env.repo.renameSettingsTemplate(DEV, "Dev").success()
        env.repo.setSettingsTemplateItems("S2", listOf(adb)).success()
        assertEquals(ConfigError.EmptyMembers("S2"), env.repo.setSettingsTemplateItems("S2", emptyList()).errorOrNull())
        val users = env.repo.setSettingsTemplateUsers("S", listOf(APP_W, NEW_APP)).success().value
        val usage = env.repo.deleteSettingsTemplate("S2").success().value

        assertEquals(UsersChange(setOf(APP_W, NEW_APP), emptySet(), setOf(NEW_APP)), users)
        assertEquals(Usage(emptySet()), usage)
        assertStored(env, env.expect {
            settingsTemplates["S"] = JsonConfig.SettingsTemplate(mutableSetOf(devOptions))
            settingsTemplates["Dev"] = settingsTemplates.remove(DEV)!!
            scope.getValue(APP_B).applySettingTemplates = mutableSetOf("Dev")
            scope.getValue(APP_W).applySettingTemplates.add("S")
            scope[NEW_APP] = AppConfig(applySettingTemplates = mutableSetOf("S"))
        })
        assertEquals(Usage(setOf(APP_W, NEW_APP)), env.repo.settingsTemplateUsage("S"))
    }

    // endregion

    // region Profiles

    @Test
    fun `updateProfile rewrites every linked app and the defaults with distinct instances`() {
        val env = env(fixture().apply { defaultConfig = materializeProfile(BANKING, bankingBody()) })
        val newBody = AppConfig(useWhitelist = true, applyTemplates = mutableSetOf(ALLOW_BANK))

        val result = env.repo.updateProfile(BANKING, newBody).success().value

        assertEquals(ProfileSyncChange(setOf(BANK1, BANK2), true), result)
        val expectedLinked = materializeProfile(BANKING, newBody)
        assertStored(env, env.expect {
            profiles[BANKING] = newBody
            scope[BANK1] = expectedLinked
            scope[BANK2] = expectedLinked
            defaultConfig = expectedLinked
        })

        val stored = env.repo.config.value
        val linked = listOf(stored.scope.getValue(BANK1), stored.scope.getValue(BANK2), stored.defaultConfig!!, stored.profiles.getValue(BANKING))
        for (i in linked.indices) for (j in linked.indices) if (i != j) {
            assertNotSame(linked[i], linked[j])
            assertNotSame(linked[i].applyTemplates, linked[j].applyTemplates)
        }
        stored.scope.getValue(BANK1).applyTemplates.add("mutated")
        assertEquals(setOf(ALLOW_BANK), stored.scope.getValue(BANK2).applyTemplates)
        assertEquals(setOf(ALLOW_BANK), stored.defaultConfig!!.applyTemplates)
    }

    @Test
    fun `materializeProfile returns independent copies`() {
        val body = bankingBody()

        val a = materializeProfile(BANKING, body)
        val b = materializeProfile(BANKING, body)
        a.applyPresets.add("x")

        assertNotSame(a, b)
        assertEquals(setOf("root_apps"), b.applyPresets)
        assertEquals(setOf("root_apps"), body.applyPresets)
        assertNull(body.profile)
    }

    @Test
    fun `createProfile and createProfileFromApp`() {
        val env = env()

        assertEquals(ConfigError.DuplicateName(BANKING), env.repo.createProfile(BANKING, AppConfig()).errorOrNull())
        env.repo.createProfile("Empty", AppConfig(profile = BANKING)).success()
        env.repo.createProfileFromApp("FromB", APP_B).success()
        env.repo.createProfileFromApp("FromW", APP_W, linkSource = false).success()

        val bConfig = env.before.scope.getValue(APP_B)
        assertStored(env, env.expect {
            profiles["Empty"] = AppConfig()
            profiles["FromB"] = bConfig
            profiles["FromW"] = scope.getValue(APP_W)
            scope[APP_B] = materializeProfile("FromB", bConfig)
        })
    }

    @Test
    fun `duplicate, rename and delete profiles`() {
        val env = env(fixture().apply { defaultConfig = materializeProfile(BANKING, bankingBody()) })

        env.repo.duplicateProfile(BANKING, "Copy").success()
        env.repo.renameProfile(BANKING, "Bank").success()
        val usage = env.repo.deleteProfile("Bank").success().value

        assertEquals(Usage(setOf(BANK1, BANK2), defaultConfig = true), usage)
        assertStored(env, env.expect {
            profiles["Copy"] = profiles.remove(BANKING)!!
            scope.getValue(BANK1).profile = null
            scope.getValue(BANK2).profile = null
            defaultConfig!!.profile = null
        })
    }

    @Test
    fun `renameProfile updates links`() {
        val env = env()

        env.repo.renameProfile(BANKING, "Bank").success()

        assertEquals(Usage(setOf(BANK1, BANK2)), env.repo.profileUsage("Bank"))
        assertEquals(setOf("Bank"), env.repo.config.value.profiles.keys)
    }

    @Test
    fun `linkProfile replaces setups and creates configs`() {
        val env = env()

        val result = env.repo.linkProfile(listOf(APP_B, NEW_APP), BANKING).success().value

        assertEquals(ProfileUsersChange(setOf(APP_B, NEW_APP), setOf(NEW_APP)), result)
        assertStored(env, env.expect {
            scope[APP_B] = materializeProfile(BANKING, bankingBody())
            scope[NEW_APP] = materializeProfile(BANKING, bankingBody())
        })
        assertEquals(
            ConfigError.NotFound(ConfigObjectKind.PROFILE, "Missing"),
            env.repo.linkProfile(listOf(APP_B), "Missing").errorOrNull(),
        )
    }

    @Test
    fun `setProfileUsers links new users and unlinks removed ones keeping values`() {
        val env = env()

        val result = env.repo.setProfileUsers(BANKING, listOf(BANK1, APP_W)).success().value

        assertEquals(ProfileUsersChange(setOf(APP_W), emptySet(), setOf(BANK2)), result)
        assertStored(env, env.expect {
            scope.getValue(BANK2).profile = null
            scope[APP_W] = materializeProfile(BANKING, bankingBody())
        })
    }

    @Test
    fun `detach keeps values`() {
        val env = env()

        assertTrue(env.repo.detach(BANK1).success().value)
        assertFalse(env.repo.detach(BANK1).success().value)
        assertStored(env, env.expect { scope.getValue(BANK1).profile = null })
    }

    @Test
    fun `outOfSync detects drift ignoring the link and reapplyProfile fixes it`() {
        val env = env(fixture().apply {
            scope.getValue(BANK2).applyPresets.add("xposed_modules")
            scope.getValue(BANK1).restrictedZygotePermissions = listOf()
        })

        assertFalse(env.repo.isOutOfSync(BANK1))
        assertTrue(env.repo.isOutOfSync(BANK2))
        assertFalse(env.repo.isOutOfSync(APP_B))
        assertEquals(setOf(BANK2), env.repo.outOfSyncApps())

        env.repo.reapplyProfile(BANK2).success()

        assertTrue(env.repo.outOfSyncApps().isEmpty())
        assertEquals(materializeProfile(BANKING, bankingBody()), env.repo.config.value.scope[BANK2])
    }

    @Test
    fun `identicalSetupGroups groups unlinked apps by setup`() {
        val env = env(fixture().apply {
            scope["c1"] = AppConfig(applyTemplates = mutableSetOf(HIDE_ROOT, "x"), restrictedZygotePermissions = listOf(1, 2))
            scope["c2"] = AppConfig(applyTemplates = mutableSetOf("x", HIDE_ROOT), restrictedZygotePermissions = listOf(2, 1))
            scope["c3"] = AppConfig(applyTemplates = mutableSetOf("x", HIDE_ROOT), restrictedZygotePermissions = listOf(2, 1))
            scope["d1"] = AppConfig(useWhitelist = true)
            scope["d2"] = AppConfig(useWhitelist = true)
            scope["single"] = AppConfig(hideInstallationSource = true)
        })

        val groups = env.repo.identicalSetupGroups()

        assertEquals(listOf(setOf("c1", "c2", "c3"), setOf("d1", "d2")), groups)
    }

    // endregion

    // region Undo, reload and guards

    @Test
    fun `undo restores byte-identical JSON step by step`() {
        val env = env()
        val states = mutableListOf(env.store.json)

        env.repo.restrict(NEW_APP).success(); states += env.store.json
        env.repo.setMode(APP_B, true).success(); states += env.store.json
        env.repo.updateProfile(BANKING, AppConfig(hideInstallationSource = true)).success()

        for (expected in states.reversed()) {
            assertTrue(env.repo.canUndo.value)
            env.repo.undo().success()
            assertEquals(expected, env.store.json)
            assertEquals(expected, env.repo.config.value.toString())
        }
        assertFalse(env.repo.canUndo.value)
        assertEquals(ConfigError.NothingToUndo, env.repo.undo().errorOrNull())
    }

    @Test
    fun `undo stack is bounded`() {
        val env = env()

        repeat(25) { env.repo.restrict("pkg$it").success() }
        repeat(ConfigRepository.DEFAULT_UNDO_LIMIT) { env.repo.undo().success() }

        assertEquals(ConfigError.NothingToUndo, env.repo.undo().errorOrNull())
        assertEquals(setOf("pkg0", "pkg1", "pkg2", "pkg3", "pkg4"), env.repo.config.value.scope.keys.filter { it.startsWith("pkg") }.toSet())
    }

    @Test
    fun `external edits clear undo and are picked up`() {
        val env = env()
        env.repo.restrict(NEW_APP).success()

        env.store.externalEdit { it.maxLogSize = 1024 }
        env.repo.refresh()

        assertFalse(env.repo.canUndo.value)
        assertEquals(1024, env.repo.config.value.maxLogSize)

        env.repo.restrict("other").success()
        env.store.externalEdit { it.maxLogSize = 2048 }
        assertEquals(ConfigError.NothingToUndo, env.repo.undo().errorOrNull())
        assertEquals(2048, env.repo.config.value.maxLogSize)
    }

    @Test
    fun `reloadFromService reloads and clears undo`() {
        val env = env()
        env.repo.restrict(NEW_APP).success()
        env.store.serviceFileJson = JsonConfig(maxLogSize = 64).toString()

        env.repo.reloadFromService()

        assertEquals(1, env.store.reloads)
        assertFalse(env.repo.canUndo.value)
        assertEquals(64, env.repo.config.value.maxLogSize)
    }

    @Test
    fun `read-only mode refuses writes`() {
        var writable = false
        val env = env(writable = { writable })

        assertEquals(ConfigError.ReadOnly, env.repo.restrict(NEW_APP).errorOrNull())
        assertEquals(ConfigError.ReadOnly, env.repo.undo().errorOrNull())
        assertEquals(0, env.store.writes)

        writable = true
        env.repo.restrict(NEW_APP).success()
        assertEquals(1, env.store.writes)
    }

    @Test
    fun `failures leave the store untouched`() {
        val env = env()

        assertEquals(ConfigError.NotRestricted(NEW_APP), env.repo.setMode(NEW_APP, true).errorOrNull())
        assertEquals(ConfigError.NotFound(ConfigObjectKind.LIST, "x"), env.repo.deleteList("x").errorOrNull())
        assertEquals(ConfigError.NotFound(ConfigObjectKind.PROFILE, "x"), env.repo.updateProfile("x", AppConfig()).errorOrNull())
        assertEquals(0, env.store.writes)
        assertFalse(env.repo.canUndo.value)
    }

    @Test
    fun `emitted snapshots are fresh instances`() {
        val env = env()
        val first = env.repo.config.value

        env.repo.restrict(NEW_APP).success()

        assertNotSame(first, env.repo.config.value)
        assertFalse(NEW_APP in first.scope)
    }

    // endregion

    private companion object {
        const val HIDE_ROOT = "Hide root"
        const val ALLOW_BANK = "Allow bank"
        const val DEV = "Dev settings"
        const val BANKING = "Banking"
        const val APP_B = "com.app.black"
        const val APP_W = "com.app.white"
        const val BANK1 = "com.bank.one"
        const val BANK2 = "com.bank.two"
        const val NEW_APP = "com.app.new"
    }
}
