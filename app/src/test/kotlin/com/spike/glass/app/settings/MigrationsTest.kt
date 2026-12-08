package com.spike.glass.app.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * P-005: changing a default is not a migration. These cover the **upgrade
 * path** — an install that already has settings stored — not just the fresh
 * install, which is the case that shipped broken twice (labels, variant).
 *
 * The rung values are read from the constants, so bumping a version in
 * production without updating the ladder fails here.
 */
class MigrationsTest {

    @Test
    fun freshInstallGetsEveryRung() {
        val out = Migrations.apply(StoredSettings(migrationsVersion = 0))
        assertEquals(false, out.showTabLabels)
        assertEquals("V3", out.variant)
        assertEquals(MIGRATION_VERSION, out.migrationsVersion)
    }

    /** The defect being fixed: an upgrade that kept the old flat-pill variant. */
    @Test
    fun upgradeFromV1StoredFlatPillIsForcedToTheLensVariant() {
        val out = Migrations.apply(
            StoredSettings(migrationsVersion = 1, showTabLabels = true, variant = "V1"),
        )
        assertEquals("V3", out.variant)
        assertEquals(VARIANT_MIGRATION_VERSION, out.migrationsVersion)
    }

    /** Rung 2 already ran: labels stay as the user left them, variant still upgrades. */
    @Test
    fun upgradeFromV2KeepsTheUsersLabelChoice() {
        val out = Migrations.apply(
            StoredSettings(migrationsVersion = 2, showTabLabels = true, variant = "V0"),
        )
        assertEquals(true, out.showTabLabels)
        assertEquals("V3", out.variant)
        assertEquals(3, out.migrationsVersion)
    }

    /** Fully migrated install: the ladder must touch nothing. */
    @Test
    fun alreadyMigratedIsANoOp() {
        val stored = StoredSettings(migrationsVersion = 3, showTabLabels = true, variant = "V2")
        val out = Migrations.apply(stored)
        assertEquals(stored, out)
        assertNull("no rung may fire at 3", Migrations.apply(stored.copy(migrationsVersion = 3)).variant?.takeIf { it != "V2" })
    }

    /** A user who deliberately picks another variant after upgrading keeps it. */
    @Test
    fun userChoiceAfterMigrationSurvivesTheNextLaunch() {
        val migrated = Migrations.apply(StoredSettings(migrationsVersion = 0))
        val userPicked = migrated.copy(variant = "V1")
        val nextLaunch = Migrations.apply(userPicked)
        assertEquals("V1", nextLaunch.variant)
    }

    /** Idempotent: running twice is the same as running once. */
    @Test
    fun migrationIsIdempotent() {
        val once = Migrations.apply(StoredSettings(migrationsVersion = 0))
        val twice = Migrations.apply(once)
        assertEquals(once, twice)
    }

    /** A future marker (downgrade to an older build) must not re-run rungs. */
    @Test
    fun unknownHigherMarkerDoesNotReRun() {
        val stored = StoredSettings(migrationsVersion = 99, showTabLabels = true, variant = "V1")
        val out = Migrations.apply(stored)
        assertEquals(stored, out)
    }

    /** The constants must stay ordered, or a rung is silently skipped. */
    @Test
    fun rungsAreOrderedAndTheTopMatchesTheMarker() {
        assertEquals(2, LABELS_MIGRATION_VERSION)
        assertEquals(3, VARIANT_MIGRATION_VERSION)
        assertEquals(VARIANT_MIGRATION_VERSION, MIGRATION_VERSION)
    }
}
