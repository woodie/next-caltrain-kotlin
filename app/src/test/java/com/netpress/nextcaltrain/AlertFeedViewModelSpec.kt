package com.netpress.nextcaltrain

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class AlertFeedViewModelSpec : DescribeSpec({

    beforeSpec { Dispatchers.setMain(UnconfinedTestDispatcher()) }
    afterSpec { Dispatchers.resetMain() }

    describe("AlertFeedViewModel") {
        val json =
            """[{"Alert":{"InformedEntity":[{"Trip":{"TripId":"CT:805"}}],""" +
                """"HeaderText":{"Translation":[{"Text":"Late","Language":"en"}]}}}]"""

        var status = 200
        var fetches = 0
        lateinit var feed: AlertFeedViewModel

        beforeEach {
            status = 200
            fetches = 0
            feed = AlertFeedViewModel(
                FakeScheduleHttpClient(
                    getHandler = {
                        fetches += 1
                        ScheduleHttpResult(status, json)
                    },
                ),
            )
            feed.refreshIfDue(nowMillis = 0L)
        }

        context("when the app opens") {
            it("fetches once") { fetches shouldBe 1 }

            it("has the alerts") { feed.alerts.value.map { it.text } shouldBe listOf("Late") }
        }

        context("just before 2 minutes") {
            beforeEach { feed.refreshIfDue(nowMillis = 119_000L) }

            it("has not fetched again") { fetches shouldBe 1 }
        }

        context("after 2 minutes") {
            beforeEach { feed.refreshIfDue(nowMillis = 120_000L) }

            it("fetches again") { fetches shouldBe 2 }
        }

        context("when the next fetch fails") {
            beforeEach {
                status = 500
                feed.refreshIfDue(nowMillis = 120_000L)
            }

            it("has no alerts") { feed.alerts.value.shouldBeEmpty() }
        }
    }
})
