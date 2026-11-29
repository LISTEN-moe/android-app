package me.echeung.moemoekyun.service

import io.kotest.matchers.shouldBe
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import me.echeung.moemoekyun.client.api.Station
import me.echeung.moemoekyun.client.model.Event
import me.echeung.moemoekyun.domain.radio.RadioState
import org.junit.jupiter.api.Test

class PlaybackMetadataTest {
    @Test
    fun `audience changes skip metadata updates but artwork and station changes reach the player`() = runTest {
        val initial = RadioState(station = Station.JPOP)
        val audience = initial.copy(listeners = 42, queueCount = 3)
        val artwork = audience.copy(event = Event("Live", "https://example.com/live.jpg"))
        val station = artwork.copy(station = Station.KPOP)

        flowOf(initial, audience, artwork, station).distinctPlaybackMetadata().toList() shouldBe
            listOf(initial, artwork, station)
    }
}
