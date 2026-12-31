package com.desikcal.app.ui

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.desikcal.app.core.media.ImageCompressor
import com.desikcal.app.core.util.AppError
import com.desikcal.app.data.remote.AnalyzeMealApi
import com.desikcal.app.data.remote.AnalyzeMealResult
import com.desikcal.app.data.remote.AuthDataSource
import com.desikcal.app.data.remote.MealPhotoStorageDataSource
import com.desikcal.app.data.repository.UserRepository
import com.desikcal.app.domain.model.IndianUnit
import com.desikcal.app.domain.model.MacroTotals
import com.desikcal.app.domain.model.MealItem
import com.desikcal.app.domain.model.MealSlot
import com.desikcal.app.domain.model.NutritionSource
import com.desikcal.app.ui.review.ReviewDraftHolder
import com.desikcal.app.ui.scan.ScanErrorKind
import com.desikcal.app.ui.scan.ScanEvent
import com.desikcal.app.ui.scan.ScanUiState
import com.desikcal.app.ui.scan.ScanViewModel
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ScanViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    private lateinit var imageCompressor: ImageCompressor
    private lateinit var authDataSource: AuthDataSource
    private lateinit var photoStorageDataSource: MealPhotoStorageDataSource
    private lateinit var analyzeMealApi: AnalyzeMealApi
    private lateinit var userRepository: UserRepository
    private lateinit var reviewDraftHolder: ReviewDraftHolder

    private val testUid = "user-123"
    private val sampleBytes = byteArrayOf(1, 2, 3, 4)

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        imageCompressor = mockk(relaxed = true)
        authDataSource = mockk(relaxed = true)
        photoStorageDataSource = mockk(relaxed = true)
        analyzeMealApi = mockk(relaxed = true)
        userRepository = mockk(relaxed = true)
        reviewDraftHolder = ReviewDraftHolder()

        every { authDataSource.currentUid } returns testUid
        every { userRepository.observeProfile(testUid) } returns flowOf(null)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(slot: MealSlot = MealSlot.LUNCH): ScanViewModel =
        ScanViewModel(
            savedStateHandle = SavedStateHandle(mapOf("mealSlot" to slot.wireName)),
            imageCompressor = imageCompressor,
            authDataSource = authDataSource,
            photoStorageDataSource = photoStorageDataSource,
            analyzeMealApi = analyzeMealApi,
            userRepository = userRepository,
            reviewDraftHolder = reviewDraftHolder
        )

    @Test
    fun `offline error transitions UI state to OFFLINE with manual search option`() = runTest {
        coEvery {
            photoStorageDataSource.uploadMealPhoto(testUid, any(), sampleBytes)
        } returns Result.failure(AppError.Offline)

        val viewModel = createViewModel()
        viewModel.analyzeBytes(sampleBytes, "/tmp/photo.jpg")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state is ScanUiState.Error)
        val error = state as ScanUiState.Error
        assertEquals(ScanErrorKind.OFFLINE, error.kind)
        assertTrue(error.canRetry)
        assertNull(reviewDraftHolder.getDraft())
    }

    @Test
    fun `quota exceeded error transitions UI state to QUOTA_EXCEEDED`() = runTest {
        coEvery {
            photoStorageDataSource.uploadMealPhoto(testUid, any(), sampleBytes)
        } returns Result.success("users/$testUid/meals/m1.jpg")
        coEvery {
            analyzeMealApi.analyze(any(), any(), any(), any())
        } returns Result.failure(AppError.QuotaExceeded())

        val viewModel = createViewModel()
        viewModel.analyzeBytes(sampleBytes, "/tmp/photo.jpg")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state is ScanUiState.Error)
        val error = state as ScanUiState.Error
        assertEquals(ScanErrorKind.QUOTA_EXCEEDED, error.kind)
        assertNull(reviewDraftHolder.getDraft())
    }

    @Test
    fun `isNonFood response transitions to NON_FOOD state and never populates draft`() = runTest {
        coEvery {
            photoStorageDataSource.uploadMealPhoto(testUid, any(), sampleBytes)
        } returns Result.success("users/$testUid/meals/m1.jpg")
        coEvery {
            analyzeMealApi.analyze(any(), any(), any(), any())
        } returns Result.success(
            AnalyzeMealResult(
                mealId = "meal-nonfood",
                isNonFood = true,
                items = emptyList(),
                totals = MacroTotals(),
                quotaUsed = 1,
                quotaLimit = 10
            )
        )

        val viewModel = createViewModel()
        viewModel.analyzeBytes(sampleBytes, "/tmp/photo.jpg")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state is ScanUiState.Error)
        assertEquals(ScanErrorKind.NON_FOOD, (state as ScanUiState.Error).kind)
        assertNull(reviewDraftHolder.getDraft())
    }

    @Test
    fun `empty items response transitions to NON_FOOD state and never populates draft`() = runTest {
        coEvery {
            photoStorageDataSource.uploadMealPhoto(testUid, any(), sampleBytes)
        } returns Result.success("users/$testUid/meals/m1.jpg")
        coEvery {
            analyzeMealApi.analyze(any(), any(), any(), any())
        } returns Result.success(
            AnalyzeMealResult(
                mealId = "meal-empty",
                isNonFood = false,
                items = emptyList(),
                totals = MacroTotals(),
                quotaUsed = 1,
                quotaLimit = 10
            )
        )

        val viewModel = createViewModel()
        viewModel.analyzeBytes(sampleBytes, "/tmp/photo.jpg")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state is ScanUiState.Error)
        assertEquals(ScanErrorKind.NON_FOOD, (state as ScanUiState.Error).kind)
        assertNull(reviewDraftHolder.getDraft())
    }

    @Test
    fun `valid analyze response populates ReviewDraftHolder and emits NavigateToReview event`() = runTest {
        val detectedItems = listOf(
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
        )

        coEvery {
            photoStorageDataSource.uploadMealPhoto(testUid, any(), sampleBytes)
        } returns Result.success("users/$testUid/meals/meal-ok.jpg")
        coEvery {
            analyzeMealApi.analyze(any(), any(), any(), any())
        } returns Result.success(
            AnalyzeMealResult(
                mealId = "meal-ok",
                isNonFood = false,
                items = detectedItems,
                totals = MacroTotals(180, 9.0, 22.0, 6.0, 5.0),
                quotaUsed = 1,
                quotaLimit = 10
            )
        )

        val viewModel = createViewModel(MealSlot.DINNER)
        viewModel.events.test {
            viewModel.analyzeBytes(sampleBytes, "/tmp/dinner.jpg")
            advanceUntilIdle()

            val event = awaitItem()
            assertEquals(ScanEvent.NavigateToReview("meal-ok", MealSlot.DINNER), event)

            val draft = reviewDraftHolder.getDraft()
            assertNotNull(draft)
            assertEquals("meal-ok", draft?.mealId)
            assertEquals(MealSlot.DINNER, draft?.mealSlot)
            assertEquals(1, draft?.items?.size)
            assertEquals("/tmp/dinner.jpg", draft?.photoLocalPath)
            assertEquals("users/$testUid/meals/meal-ok.jpg", draft?.photoStoragePath)

            cancelAndIgnoreRemainingEvents()
        }
    }
}
