package com.desikcal.app.data.repository

import com.desikcal.app.data.local.dao.MealDao
import com.desikcal.app.data.local.entity.MealEntity
import com.desikcal.app.data.local.entity.MealItemEntity
import com.desikcal.app.data.local.entity.MealWithItems
import com.desikcal.app.data.remote.AuthDataSource
import com.desikcal.app.data.remote.MealRemoteDataSource
import com.desikcal.app.data.sync.SyncScheduler
import com.desikcal.app.domain.model.IndianUnit
import com.desikcal.app.domain.model.Meal
import com.desikcal.app.domain.model.MealItem
import com.desikcal.app.domain.model.MealSlot
import com.desikcal.app.domain.model.NutritionSource
import com.desikcal.app.domain.model.SyncStatus
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class MealRepositoryTest {

    private lateinit var mealDao: MealDao
    private lateinit var remoteDataSource: MealRemoteDataSource
    private lateinit var authDataSource: AuthDataSource
    private lateinit var syncScheduler: SyncScheduler
    private lateinit var repository: MealRepository

    private val testUid = "user-123"

    @Before
    fun setUp() {
        mealDao = mockk(relaxed = true)
        remoteDataSource = mockk(relaxed = true)
        authDataSource = mockk(relaxed = true)
        syncScheduler = mockk(relaxed = true)

        every { authDataSource.currentUid } returns testUid

        repository = MealRepository(
            mealDao = mealDao,
            remoteDataSource = remoteDataSource,
            authDataSource = authDataSource,
            syncScheduler = syncScheduler
        )
    }

    private fun sampleMeal(
        mealId: String = "meal-1",
        syncStatus: SyncStatus = SyncStatus.PENDING,
        updatedAt: Long = 1000L
    ): Meal = Meal(
        mealId = mealId,
        dateKey = "2026-12-31",
        mealSlot = MealSlot.LUNCH,
        loggedAt = 1000L,
        items = listOf(
            MealItem(
                itemId = "item-1",
                foodId = "dal_tadka",
                name = "Dal Tadka",
                unit = IndianUnit.KATORI,
                quantity = 1.0,
                grams = 150.0,
                calories = 180,
                proteinG = 9.0,
                carbsG = 22.0,
                fatG = 6.0,
                fiberG = 5.0,
                source = NutritionSource.IFCT_VERIFIED
            )
        ),
        syncStatus = syncStatus,
        updatedAt = updatedAt
    )

    private fun sampleMealWithItems(
        mealId: String = "meal-1",
        syncStatus: SyncStatus = SyncStatus.PENDING,
        updatedAt: Long = 1000L
    ): MealWithItems = MealWithItems(
        meal = MealEntity(
            mealId = mealId,
            uid = testUid,
            dateKey = "2026-12-31",
            mealSlot = "lunch",
            loggedAt = 1000L,
            photoLocalPath = null,
            photoStoragePath = null,
            syncStatus = syncStatus.name,
            updatedAt = updatedAt
        ),
        items = listOf(
            MealItemEntity(
                itemId = "item-1",
                mealId = mealId,
                foodId = "dal_tadka",
                name = "Dal Tadka",
                unit = "katori",
                quantity = 1.0,
                grams = 150.0,
                addedOilGheeTbsp = 0.0,
                calories = 180,
                proteinG = 9.0,
                carbsG = 22.0,
                fatG = 6.0,
                fiberG = 5.0,
                source = "ifct_verified",
                confidence = 1.0,
                includesOilOrTadka = true
            )
        )
    )

    @Test
    fun `saveMeal writes PENDING to Room and enqueues meal sync`() = runTest {
        val mealSlot = slot<MealEntity>()
        val itemsSlot = slot<List<MealItemEntity>>()
        coEvery { mealDao.upsertMealWithItems(capture(mealSlot), capture(itemsSlot)) } just Runs

        val inputMeal = sampleMeal(syncStatus = SyncStatus.SYNCED, updatedAt = 500L)
        repository.saveMeal(inputMeal)

        assertEquals(SyncStatus.PENDING.name, mealSlot.captured.syncStatus)
        assertEquals(testUid, mealSlot.captured.uid)
        assertTrue(mealSlot.captured.updatedAt > 500L)
        assertEquals(1, itemsSlot.captured.size)
        verify(exactly = 1) { syncScheduler.enqueueMealSync() }
    }

    @Test
    fun `syncPending pushes PENDING meals and marks them synced`() = runTest {
        val pending = sampleMealWithItems(mealId = "meal-pending", syncStatus = SyncStatus.PENDING, updatedAt = 2000L)
        coEvery { mealDao.getPendingSyncMeals(testUid) } returns listOf(pending)
        coEvery { remoteDataSource.getMealUpdatedAt(testUid, "meal-pending") } returns 1500L
        coEvery { remoteDataSource.upsertMeal(testUid, any()) } just Runs
        coEvery { mealDao.markSynced("meal-pending") } just Runs

        val result = repository.syncPending(testUid)

        assertTrue(result.isSuccess)
        coVerify(exactly = 1) { remoteDataSource.upsertMeal(testUid, match { it.mealId == "meal-pending" }) }
        coVerify(exactly = 1) { mealDao.markSynced("meal-pending") }
    }

    @Test
    fun `deleteMeal writes DELETED tombstone and syncPending deletes remotely then hard deletes`() = runTest {
        coEvery { mealDao.markDeleted("meal-del", any()) } just Runs
        repository.deleteMeal("meal-del")

        coVerify(exactly = 1) { mealDao.markDeleted("meal-del", any()) }
        verify(exactly = 1) { syncScheduler.enqueueMealSync() }

        val tombstone = sampleMealWithItems(mealId = "meal-del", syncStatus = SyncStatus.DELETED, updatedAt = 3000L)
        coEvery { mealDao.getPendingSyncMeals(testUid) } returns listOf(tombstone)
        coEvery { remoteDataSource.deleteMeal(testUid, "meal-del") } just Runs
        coEvery { mealDao.deleteHard("meal-del") } just Runs

        val syncResult = repository.syncPending(testUid)

        assertTrue(syncResult.isSuccess)
        coVerify(exactly = 1) { remoteDataSource.deleteMeal(testUid, "meal-del") }
        coVerify(exactly = 1) { mealDao.deleteHard("meal-del") }
        coVerify(exactly = 0) { remoteDataSource.upsertMeal(any(), any()) }
    }

    @Test
    fun `reconcileRecent does not overwrite local DELETED tombstone with older remote meal`() = runTest {
        val olderRemoteMeal = sampleMeal(mealId = "meal-tomb", syncStatus = SyncStatus.SYNCED, updatedAt = 1000L)
        val localTombstone = sampleMealWithItems(mealId = "meal-tomb", syncStatus = SyncStatus.DELETED, updatedAt = 2000L)

        coEvery { remoteDataSource.fetchMealsSince(testUid, any()) } returns listOf(olderRemoteMeal)
        coEvery { mealDao.getMealById("meal-tomb") } returns localTombstone

        val result = repository.reconcileRecent(testUid, daysBack = 30)

        assertTrue(result.isSuccess)
        coVerify(exactly = 0) { mealDao.upsertMealWithItems(any(), any()) }
    }

    @Test
    fun `reconcileRecent never resurrects local DELETED tombstone even when remote is newer`() = runTest {
        val newerRemoteMeal = sampleMeal(mealId = "meal-tomb-skew", syncStatus = SyncStatus.SYNCED, updatedAt = 5000L)
        val localTombstone = sampleMealWithItems(mealId = "meal-tomb-skew", syncStatus = SyncStatus.DELETED, updatedAt = 2000L)

        coEvery { remoteDataSource.fetchMealsSince(testUid, any()) } returns listOf(newerRemoteMeal)
        coEvery { mealDao.getMealById("meal-tomb-skew") } returns localTombstone

        val result = repository.reconcileRecent(testUid, daysBack = 30)

        assertTrue(result.isSuccess)
        coVerify(exactly = 0) { mealDao.upsertMealWithItems(any(), any()) }
    }
}
