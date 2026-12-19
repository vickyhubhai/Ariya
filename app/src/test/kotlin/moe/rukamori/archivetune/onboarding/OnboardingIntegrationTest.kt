/*
 * Ariya (2026) | by Vicky
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.onboarding

import com.google.common.collect.ImmutableList
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import moe.rukamori.archivetune.innertube.models.ArtistItem
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OnboardingIntegrationTest {
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun artist(id: String, name: String) =
        ArtistItem(
            id = id,
            title = name,
            thumbnail = "https://example.com/$id.jpg",
            channelId = null,
            shuffleEndpoint = null,
            radioEndpoint = null,
        )

    @Test
    fun buildOnboardingUiState_includesLanguageRightAfterWelcome() {
        val buildUiState = BuildOnboardingUiStateUseCase()
        val data =
            OnboardingData(
                shouldShowOnboarding = true,
                permissions = ImmutableList.of(),
            )
        val uiState = buildUiState(data, currentPage = 0)

        assertEquals(6, uiState.pages.size)
        assertEquals(OnboardingPageId.WELCOME, uiState.pages[0].id)
        assertEquals(OnboardingPageId.LANGUAGE, uiState.pages[1].id)
        assertEquals(OnboardingPageId.PERMISSIONS, uiState.pages[2].id)
        assertEquals(OnboardingPageId.CUSTOMIZATION, uiState.pages[3].id)
        assertEquals(OnboardingPageId.ARTISTS, uiState.pages[4].id)
        assertEquals(OnboardingPageId.COMMUNITY, uiState.pages[5].id)
    }

    @Test
    fun onboardingViewModel_advancesPagesAndCompletesOnLastOrSkip() =
        runTest {
            val shouldShow = MutableStateFlow(true)
            val repository = mockk<OnboardingRepository>()
            every { repository.observeShouldShowOnboarding() } returns shouldShow
            every { repository.currentPermissions() } returns ImmutableList.of()
            coEvery { repository.markCompleted() } coAnswers {
                shouldShow.value = false
            }

            val viewModel =
                OnboardingViewModel(
                    observeOnboardingDataUseCase = ObserveOnboardingDataUseCase(repository),
                    buildOnboardingUiStateUseCase = BuildOnboardingUiStateUseCase(),
                    completeOnboardingUseCase = CompleteOnboardingUseCase(repository),
                )

            val collectJob =
                backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                    viewModel.screenState.collect()
                }
            advanceUntilIdle()

            val initial =
                viewModel.screenState.first { it is OnboardingScreenState.Success } as OnboardingScreenState.Success
            assertEquals(0, initial.uiState.currentPage)

            viewModel.onNext()
            val afterNext =
                viewModel.screenState.first {
                    it is OnboardingScreenState.Success && it.uiState.currentPage == 1
                } as OnboardingScreenState.Success
            assertEquals(1, afterNext.uiState.currentPage)
            assertEquals(OnboardingPageId.LANGUAGE, afterNext.uiState.pages[afterNext.uiState.currentPage].id)

            viewModel.complete()
            advanceUntilIdle()
            coVerify(exactly = 1) { repository.markCompleted() }
            collectJob.cancel()
        }

    @Test
    fun artistChain_insertsUniqueSimilarArtistsImmediatelyAfterAnchor() {
        val a1 = artist("UC_1", "Arijit Singh")
        val a2 = artist("UC_2", "Pritam")
        val a3 = artist("UC_3", "Shreya Ghoshal")
        val c1 = artist("UC_4", "Atif Aslam")
        val c2 = artist("UC_2", "Pritam") // duplicate in grid already
        val c3 = artist("UC_5", "Mohit Chauhan")

        val (updated, inserted) =
            OnboardingArtistChain.insertSimilarArtists(
                current = listOf(a1, a2, a3),
                anchor = a1,
                candidates = listOf(c1, c2, c3, a1),
                limit = 5,
            )

        assertEquals(listOf("UC_4", "UC_5"), inserted.map { it.id })
        assertEquals(listOf("UC_1", "UC_4", "UC_5", "UC_2", "UC_3"), updated.map { it.id })
    }

    @Test
    fun artistChain_whenAnchorNotInPopular_prependsAnchorAndFreshSimilar() {
        val a1 = artist("UC_1", "Arijit Singh")
        val searchAnchor = artist("UC_99", "Nusrat")
        val c1 = artist("UC_100", "Rahat")

        val (updated, inserted) =
            OnboardingArtistChain.insertSimilarArtists(
                current = listOf(a1),
                anchor = searchAnchor,
                candidates = listOf(c1),
            )

        assertEquals(listOf("UC_100"), inserted.map { it.id })
        assertEquals(listOf("UC_99", "UC_100", "UC_1"), updated.map { it.id })
        assertTrue(updated.distinctBy { it.id }.size == updated.size)
    }
}
