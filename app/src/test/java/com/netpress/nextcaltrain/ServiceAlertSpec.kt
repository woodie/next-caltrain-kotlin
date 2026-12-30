package com.netpress.nextcaltrain

import com.netpress.kwick.justBeforeEach
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldBeEmpty
import kotlinx.coroutines.test.runTest

class ServiceAlertSpec : DescribeSpec({

    describe("ServiceAlert.fetchFromNetwork()") {
        var status = 200
        var header = ""
        var entity = ""
        val fakeHttp = FakeScheduleHttpClient(
            getHandler = {
                ScheduleHttpResult(
                    status,
                    """[{"Id":"CT_1","Alert":{"ActivePeriod":[{"Start":1000,"End":2000}],""" +
                        """"InformedEntity":[$entity],""" +
                        """"HeaderText":{"Translation":[{"Text":"El tren","Language":"es"},""" +
                        """{"Text":"$header","Language":"en"}]},""" +
                        """"DescriptionText":{"Translation":[{"Text":"Expect delays. ","Language":"en"}]}}}]""",
                )
            },
        )

        beforeEach {
            status = 200
            header = "Train 805 is running late."
            entity = """{"AgencyId":"CT","Trip":{"TripId":"CT:805"}}"""
        }

        context("with an alert for a train") {
            it("has the train number, the English header and the active period") {
                runTest {
                    val period = 1_000_000L until 2_000_000L

                    ServiceAlert.fetchFromNetwork(fakeHttp) shouldBe
                        listOf(ServiceAlert(listOf(805), emptyList(), "Train 805 is running late.", listOf(period)))
                }
            }
        }

        context("with an alert that has no header") {
            beforeEach { header = "" }

            it("uses the description") {
                runTest { ServiceAlert.fetchFromNetwork(fakeHttp).first().text shouldBe "Expect delays." }
            }
        }

        context("with an alert for a station") {
            beforeEach {
                header = "Board on the southbound tracks."
                entity = """{"AgencyId":"CT"},{"AgencyId":"CT","StopId":"palo_alto"}"""
            }

            it("has the station id") {
                runTest { ServiceAlert.fetchFromNetwork(fakeHttp).first().stopIds shouldBe listOf("palo_alto") }
            }
        }

        context("with a station notice that names a train") {
            beforeEach { entity = """{"AgencyId":"CT","StopId":"palo_alto"}""" }

            it("leaves it out") {
                runTest { ServiceAlert.fetchFromNetwork(fakeHttp).shouldBeEmpty() }
            }
        }

        context("with a notice for most stations") {
            beforeEach {
                header = "Arrive early."
                entity = stationIds.values.joinToString(",") { """{"AgencyId":"CT","StopId":"${it.first()}"}""" }
            }

            it("leaves it out") {
                runTest { ServiceAlert.fetchFromNetwork(fakeHttp).shouldBeEmpty() }
            }
        }

        context("when the server responds with a non-2xx status") {
            beforeEach { status = 500 }

            it("throws with that status code") {
                runTest {
                    val error = shouldThrow<ScheduleError> { ServiceAlert.fetchFromNetwork(fakeHttp) }

                    error.message shouldBe "The server responded with status 500."
                }
            }
        }
    }

    describe("ServiceAlert.text()") {
        fun tripOn(vararg trainIds: Int) =
            Trip(id = trainIds.first(), legs = trainIds.map { Leg(it, "Palo Alto", 480) }, arrive = 540)

        fun stationAlert(stopId: String, text: String) = ServiceAlert(emptyList(), listOf(stopId), text)

        var alerts = emptyList<ServiceAlert>()
        var trip: Trip? = null
        var swapped = false
        var text = ""

        beforeEach {
            alerts = listOf(
                ServiceAlert(listOf(503, 105), emptyList(), "503 runs ahead of 105"),
                ServiceAlert(listOf(805), emptyList(), "805 is late"),
            )
            trip = tripOn(503)
            swapped = false
        }

        justBeforeEach { text = ServiceAlert.text(alerts, trip, swapped, nowMillis = 1000L) }

        context("for a train with an alert") {
            it("is that alert") { text shouldBe "503 runs ahead of 105" }
        }

        context("for a train with no alert") {
            beforeEach { trip = tripOn(401) }

            it("is empty") { text.shouldBeEmpty() }
        }

        context("for a transfer with an alert for each train") {
            beforeEach { trip = tripOn(805, 503) }

            it("is both alerts") { text shouldBe "503 runs ahead of 105 • 805 is late" }
        }

        context("with an alert for the origin") {
            beforeEach { alerts = listOf(stationAlert("palo_alto", "Board southbound")) }

            it("is that alert") { text shouldBe "Board southbound" }
        }

        context("with an alert for one of the origin's platforms") {
            beforeEach { alerts = listOf(stationAlert("70171", "Board southbound")) }

            it("is that alert") { text shouldBe "Board southbound" }
        }

        context("with an alert for another station") {
            beforeEach { alerts = listOf(stationAlert("san_mateo", "No elevator")) }

            it("is empty") { text.shouldBeEmpty() }
        }

        context("for tomorrow's train with the same number") {
            beforeEach { trip = tripOn(503).copy(isFuture = true) }

            it("is empty") { text.shouldBeEmpty() }
        }

        context("for a train on a swapped schedule") {
            beforeEach { swapped = true }

            it("is empty") { text.shouldBeEmpty() }
        }

        context("with no train selected") {
            beforeEach { trip = null }

            it("is empty") { text.shouldBeEmpty() }
        }

        context("during the active period") {
            beforeEach { alerts = listOf(ServiceAlert(listOf(503), emptyList(), "Late", listOf(1000L until 2000L))) }

            it("is that alert") { text shouldBe "Late" }
        }

        context("after the active period") {
            beforeEach { alerts = listOf(ServiceAlert(listOf(503), emptyList(), "Late", listOf(0L until 1000L))) }

            it("is empty") { text.shouldBeEmpty() }
        }

        context("before the active period") {
            beforeEach { alerts = listOf(ServiceAlert(listOf(503), emptyList(), "Late", listOf(1001L until 2000L))) }

            it("is empty") { text.shouldBeEmpty() }
        }
    }
})
