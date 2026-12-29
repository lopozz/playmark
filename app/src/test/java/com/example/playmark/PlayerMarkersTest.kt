package com.example.playmark

import org.junit.Assert.assertEquals
import org.junit.Test

class PlayerMarkersTest {
    @Test fun readsAutoChaptersFromThePlayerAndIgnoresHeatmapData() {
        val data = """
            {"playerOverlays":{"playerOverlayRenderer":{
              "decoratedPlayerBarRenderer":{"decoratedPlayerBarRenderer":{"playerBar":{
                "multiMarkersPlayerBarRenderer":{"markersMap":[
                  {"key":"HEATSEEKER","value":{}},
                  {"key":"AUTO_CHAPTERS","value":{"chapters":[
                    {"chapterRenderer":{"title":{"simpleText":"The nature of attachment"},"timeRangeStartMillis":0}},
                    {"chapterRenderer":{"title":{"simpleText":"Dangers of attachment"},"timeRangeStartMillis":323150}},
                    {"chapterRenderer":{"title":{"simpleText":"Ending attachment"},"timeRangeStartMillis":684403}}
                  ]}}
                ]}
              }}}
            }}}
        """.trimIndent()
        val expected = listOf(VideoMarker("The nature of attachment", 0),
            VideoMarker("Dangers of attachment", 323150), VideoMarker("Ending attachment", 684403))
        assertEquals(expected, parseMarkerData(data))
        for (misses in 0..4) {
            val responses = (List(misses) { emptyPlayerBar } + data).iterator()
            assertEquals(expected, requestMarkers { responses.next() })
        }
        assertEquals(emptyList<VideoMarker>(), parseMarkerData("{}"))
        assertEquals(emptyList<VideoMarker>(), parseMarkerData("""{"markersMap":"""))
    }

    private val emptyPlayerBar = """
        {"playerOverlays":{"playerOverlayRenderer":{
          "decoratedPlayerBarRenderer":{"decoratedPlayerBarRenderer":{"playerBar":{
            "multiMarkersPlayerBarRenderer":{}
          }}}
        }}}
    """.trimIndent()

    @Test fun stopsAfterFiveEmptyPlayerBars() {
        var calls = 0
        assertEquals(emptyList<VideoMarker>(), requestMarkers { calls++; emptyPlayerBar })
        assertEquals(5, calls)
    }

    @Test fun stopsOnNetworkFailureOrInvalidResponseEvenDuringRetries() {
        for (failure in listOf("", "{}", "invalid JSON")) {
            val responses = listOf(emptyPlayerBar, failure).iterator()
            assertEquals(emptyList<VideoMarker>(), requestMarkers { responses.next() })
        }
    }
}
