package no.kasseth.ttlauncher.feature.profiles

import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import no.kasseth.ttlauncher.core.data.GUEST_PROFILE_ID
import no.kasseth.ttlauncher.core.data.ProfileRepository
import no.kasseth.ttlauncher.core.data.SettingsRepository
import no.kasseth.ttlauncher.core.model.AppHub
import no.kasseth.ttlauncher.core.model.GlobalSettings
import no.kasseth.ttlauncher.core.model.LinkedPhone
import no.kasseth.ttlauncher.core.model.Phone
import no.kasseth.ttlauncher.core.model.PodcastShow
import no.kasseth.ttlauncher.core.model.Profile
import no.kasseth.ttlauncher.core.model.SpeedMarginMode
import no.kasseth.ttlauncher.core.model.StartupMode
import no.kasseth.ttlauncher.core.model.ThemeId
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModelTest {
    private class FakeProfiles(override val profiles: Flow<List<Profile>>) : ProfileRepository {
        val deleted = mutableListOf<String>()
        override suspend fun add(name: String, copyFrom: String?) = throw IOException("disk full")
        override suspend fun rename(id: String, name: String) = Unit
        override suspend fun delete(id: String) { deleted += id }
        override suspend fun setInHub(profileId: String, hub: AppHub, packageName: String, shown: Boolean) = Unit
        override suspend fun setTheme(id: String, theme: ThemeId) = Unit
        val linked = mutableListOf<LinkedPhone>()
        val unlinked = mutableListOf<String>()
        override suspend fun linkPhone(profileId: String, phone: LinkedPhone) { linked += phone }
        override suspend fun unlinkPhone(profileId: String, phoneId: String) { unlinked += phoneId }
        override suspend fun setRadioFavorite(profileId: String, stationId: String, favorite: Boolean) = Unit
        override suspend fun setLastStation(profileId: String, stationId: String) = Unit
        override suspend fun orderRadioFavorites(profileId: String, stationIds: List<String>) = Unit
        override suspend fun setRadioFavoritesOnly(profileId: String, favoritesOnly: Boolean) = Unit
        override suspend fun setPodcastFollowed(profileId: String, show: PodcastShow, followed: Boolean) = Unit
    }

    private class FakeSettings(mode: StartupMode, last: String?) : SettingsRepository {
        override val settings = MutableStateFlow(GlobalSettings(mode, discoveryTimeoutSeconds = 10, lastProfileId = last))
        override suspend fun setStartupMode(mode: StartupMode) = settings.update { it.copy(startupMode = mode) }
        override suspend fun setDiscoveryTimeout(seconds: Int) = settings.update { it.copy(discoveryTimeoutSeconds = seconds) }
        override suspend fun setLastProfile(id: String) = settings.update { it.copy(lastProfileId = id) }
        override suspend fun setSpeedWarningSound(on: Boolean) = settings.update { it.copy(speedWarningSound = on) }
        override suspend fun setSpeedMarginMode(mode: SpeedMarginMode) = settings.update { it.copy(speedMarginMode = mode) }
        override suspend fun setSpeedMarginKmh(kmh: Int) = settings.update { it.copy(speedMarginKmh = kmh) }
        override suspend fun setSpeedMarginPercent(percent: Int) = settings.update { it.copy(speedMarginPercent = percent) }
        override suspend fun setSpeedWarningMargin(limit: Int, kmh: Int) =
            settings.update { it.copy(speedWarningMargins = it.speedWarningMargins + (limit to kmh)) }
        override suspend fun setSpeedWarningDelay(seconds: Int) = settings.update { it.copy(speedWarningDelaySeconds = seconds) }
        override suspend fun setAccent(theme: ThemeId, key: String) = settings.update { it.copy(accents = it.accents + (theme to key)) }
        override suspend fun setOwnKeyboard(on: Boolean) = settings.update { it.copy(ownKeyboard = on) }
        override suspend fun setBlurredGlass(on: Boolean) = settings.update { it.copy(blurredGlass = on) }
    }

    private class FakePhones(override val isAvailable: Boolean = true) : PhoneSource {
        override val knownPhones = MutableStateFlow(KnownPhones())
        override val canLink = true
        override val connected = MutableStateFlow(emptySet<String>())
    }

    private fun profile(id: String, vararg phones: String) = Profile(id, id, phones = phones.map { LinkedPhone(Phone(it, it)) })

    private val guest = Profile(GUEST_PROFILE_ID, "Guest", isGuest = true)
    private val standard = listOf(profile("anna", "a1", "a2"), profile("bo", "b", "shared"), profile("cy", "shared"), guest)
    private val phones = FakePhones()
    private lateinit var settings: FakeSettings
    private lateinit var repository: FakeProfiles

    private fun TestScope.start(
        mode: StartupMode = StartupMode.AUTOMATIC,
        last: String? = "bo",
        profiles: List<Profile> = standard,
        source: PhoneSource = phones,
    ): ProfileViewModel {
        settings = FakeSettings(mode, last)
        repository = FakeProfiles(MutableStateFlow(profiles))
        return ProfileViewModel(repository, settings, source).also { runCurrent() }
    }

    private fun ProfileViewModel.assertSession(phase: StartupPhase, active: String?) =
        assertEquals(ProfileSession(phase, active), session.value)

    private fun TestScope.connect(vararg ids: String) {
        phones.connected.value = ids.toSet()
        runCurrent()
    }

    @Before
    fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `always ask waits for a choice and remembers it`() = runTest {
        val viewModel = start(StartupMode.ALWAYS_ASK)
        viewModel.assertSession(StartupPhase.CHOOSING, null)
        advanceTimeBy(60_000)
        viewModel.assertSession(StartupPhase.CHOOSING, null)
        viewModel.choose("anna")
        runCurrent()
        viewModel.assertSession(StartupPhase.DONE, "anna")
        assertEquals("anna", settings.settings.value.lastProfileId)
    }

    @Test
    fun `last active needs no phone`() = runTest {
        connect("a1")
        start(StartupMode.LAST_ACTIVE).assertSession(StartupPhase.DONE, "bo")
    }

    @Test
    fun `missing last profile falls back to the first`() = runTest {
        start(StartupMode.LAST_ACTIVE, last = "deleted").assertSession(StartupPhase.DONE, "anna")
        start(StartupMode.LAST_ACTIVE, last = null).assertSession(StartupPhase.DONE, "anna")
        start(StartupMode.LAST_ACTIVE, last = null, profiles = listOf(guest)).assertSession(StartupPhase.DONE, GUEST_PROFILE_ID)
    }

    @Test
    fun `no phone gives guest after the whole wait, without forgetting the last profile`() = runTest {
        val viewModel = start()
        advanceTimeBy(9_999)
        viewModel.assertSession(StartupPhase.WAITING, "bo")
        advanceTimeBy(2)
        viewModel.assertSession(StartupPhase.DONE, GUEST_PROFILE_ID)
        assertEquals("bo", settings.settings.value.lastProfileId)
    }

    @Test
    fun `an unknown phone counts as none`() = runTest {
        val viewModel = start()
        connect("stranger")
        advanceTimeBy(10_001)
        viewModel.assertSession(StartupPhase.DONE, GUEST_PROFILE_ID)
    }

    @Test
    fun `one match is used only after the wait, since another phone may follow`() = runTest {
        val viewModel = start()
        connect("a1")
        advanceTimeBy(9_000)
        viewModel.assertSession(StartupPhase.WAITING, "bo")
        advanceTimeBy(1_001)
        viewModel.assertSession(StartupPhase.DONE, "anna")
        assertEquals("anna", settings.settings.value.lastProfileId)
    }

    @Test
    fun `one match is used at once if no other profile has a phone`() = runTest {
        val viewModel = start(last = "bo", profiles = listOf(profile("anna", "a1"), profile("bo"), guest))
        viewModel.assertSession(StartupPhase.WAITING, "bo")
        connect("a1")
        viewModel.assertSession(StartupPhase.DONE, "anna")
    }

    @Test
    fun `two phones of one profile count as one profile`() = runTest {
        val viewModel = start()
        connect("a1", "a2")
        advanceTimeBy(10_001)
        viewModel.assertSession(StartupPhase.DONE, "anna")
    }

    @Test
    fun `phones of two profiles always ask`() = runTest {
        val viewModel = start()
        connect("a1")
        advanceTimeBy(5_000)
        connect("a1", "b")
        assertEquals(StartupPhase.CHOOSING, viewModel.session.value.phase)
        assertEquals(listOf("anna", "bo"), viewModel.connectedProfiles.value.map { it.id })
        viewModel.choose("anna")
        runCurrent()
        viewModel.assertSession(StartupPhase.DONE, "anna")
        assertEquals(emptyList<Profile>(), viewModel.offer.value)
    }

    @Test
    fun `one phone shared by two profiles asks`() = runTest {
        val viewModel = start()
        connect("shared")
        assertEquals(StartupPhase.CHOOSING, viewModel.session.value.phase)
        assertEquals(listOf("bo", "cy"), viewModel.connectedProfiles.value.map { it.id })
    }

    @Test
    fun `late phone only leads to an offer`() = runTest {
        val viewModel = start()
        connect("b")
        advanceTimeBy(10_001)
        viewModel.assertSession(StartupPhase.DONE, "bo")
        connect("b", "a1")
        viewModel.assertSession(StartupPhase.DONE, "bo")
        assertEquals(listOf("anna"), viewModel.offer.value.map { it.id })

        viewModel.dismissOffer()
        runCurrent()
        assertEquals(emptyList<Profile>(), viewModel.offer.value)
        viewModel.assertSession(StartupPhase.DONE, "bo")
    }

    @Test
    fun `accepting an offer switches, and the profile's own second phone is not offered`() = runTest {
        val viewModel = start()
        advanceTimeBy(10_001)
        connect("a1")
        viewModel.choose(viewModel.offer.value.single().id)
        runCurrent()
        viewModel.assertSession(StartupPhase.DONE, "anna")
        connect("a1", "a2")
        assertEquals(emptyList<Profile>(), viewModel.offer.value)
    }

    @Test
    fun `offer disappears if the phone does`() = runTest {
        val viewModel = start()
        advanceTimeBy(10_001)
        connect("a1")
        connect()
        assertEquals(emptyList<Profile>(), viewModel.offer.value)
    }

    @Test
    fun `starting to edit during the wait keeps the profile and offers the match`() = runTest {
        val viewModel = start()
        connect("a1")
        viewModel.stopWaiting()
        advanceTimeBy(20_000)
        viewModel.assertSession(StartupPhase.DONE, "bo")
        assertEquals(listOf("anna"), viewModel.offer.value.map { it.id })
    }

    @Test
    fun `choosing during the wait is final`() = runTest {
        val viewModel = start()
        connect("a1")
        viewModel.choose("cy")
        advanceTimeBy(20_000)
        viewModel.assertSession(StartupPhase.DONE, "cy")
        assertEquals(emptyList<Profile>(), viewModel.offer.value)
    }

    @Test
    fun `automatic acts as last active where phones cannot be detected`() = runTest {
        start(source = UnavailablePhoneSource).assertSession(StartupPhase.DONE, "bo")
    }

    @Test
    fun `failing phone search ends as no phone`() = runTest {
        val failing = object : PhoneSource {
            override val knownPhones = MutableStateFlow(KnownPhones())
            override val canLink = true
            override val connected = flow<Set<String>> { throw IllegalStateException("bluetooth off") }
            override val isAvailable = true
        }
        val viewModel = start(source = failing)
        advanceTimeBy(10_001)
        viewModel.assertSession(StartupPhase.DONE, GUEST_PROFILE_ID)
    }

    @Test
    fun `running startup again searches again`() = runTest {
        val viewModel = start()
        advanceTimeBy(10_001)
        viewModel.startUp()
        runCurrent()
        viewModel.assertSession(StartupPhase.WAITING, "bo")
        connect("a1")
        advanceTimeBy(10_001)
        viewModel.assertSession(StartupPhase.DONE, "anna")
    }

    @Test
    fun `unreadable profiles still give a usable session`() = runTest {
        repository = FakeProfiles(flow { throw IOException("bad database") })
        settings = FakeSettings(StartupMode.ALWAYS_ASK, null)
        val viewModel = ProfileViewModel(repository, settings, phones)
        runCurrent()
        viewModel.assertSession(StartupPhase.DONE, GUEST_PROFILE_ID)
    }

    @Test
    fun `deleting the profile in use switches to guest, and guest cannot be deleted`() = runTest {
        val viewModel = start(StartupMode.LAST_ACTIVE)
        viewModel.delete("anna")
        runCurrent()
        viewModel.assertSession(StartupPhase.DONE, "bo")
        viewModel.delete("bo")
        viewModel.delete(GUEST_PROFILE_ID)
        runCurrent()
        viewModel.assertSession(StartupPhase.DONE, GUEST_PROFILE_ID)
        assertEquals(listOf("anna", "bo"), repository.deleted)
    }

    @Test
    fun `phone is linked while it has a use, and unlinked when both are off`() = runTest {
        val viewModel = start()
        val phone = Phone("x", "Phone X")
        viewModel.setPhoneUse("bo", phone, calls = false, music = true)
        viewModel.setPhoneUse("bo", phone, calls = false, music = false)
        runCurrent()
        assertEquals(listOf(LinkedPhone(phone, calls = false, music = true)), repository.linked)
        assertEquals(listOf("x"), repository.unlinked)
    }

    @Test
    fun `failed save is reported`() = runTest {
        val viewModel = start()
        viewModel.add("New")
        viewModel.saveFailures.first()
        assertNull(viewModel.profiles.value?.find { it.name == "New" })
    }
}
