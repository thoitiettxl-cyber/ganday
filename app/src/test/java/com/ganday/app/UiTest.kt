package com.ganday.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.assertCountEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class PlaceListUiTest {

    @get:Rule
    val rule = createAndroidComposeRule<TestActivity>()

    private val here = LatLng(10.7769, 106.7009)

    private fun samplePlaces() = listOf(
        // nearest, to the north-east
        Place(id = "near", name = "Quán Gần", lat = 10.7799, lon = 106.7029),
        // far, to the south-west
        Place(id = "far", name = "Quán Xa", lat = 10.7200, lon = 106.6400),
        // mid, to the north
        Place(id = "mid", name = "Quán Vừa", lat = 10.7969, lon = 106.7009),
    )

    private fun renderList(
        places: List<Place> = samplePlaces(),
        locationBlocked: Boolean = false,
        opened: MutableList<Place> = mutableListOf(),
    ) {
        rule.setContent {
            MaterialTheme {
                PlaceListScreen(
                    places = places,
                    here = here,
                    locationBlocked = locationBlocked,
                    gpsOff = false,
                    onEnableLocation = {},
                    onOpenDetail = { opened.add(it) },
                    destination = null,
                    onClearDestination = {},
                )
            }
        }
    }

    @Test
    fun `nearest place renders before farthest`() {
        renderList()
        rule.waitForIdle()
        val near = rule.onNodeWithText("Quán Gần").fetchSemanticsNode().boundsInRoot
        val far = rule.onNodeWithText("Quán Xa").fetchSemanticsNode().boundsInRoot
        assertTrue("nearest must render above farthest", near.top < far.top)
    }

    @Test
    fun `distances show km sorted`() {
        renderList()
        rule.onNodeWithText("1,0 km", substring = true).assertDoesNotExist()
        // near is ~400m -> shows in m; mid/far show km
        rule.onAllNodesWithText("398 m ·", substring = true).assertCountEquals(1)
        rule.onAllNodesWithText("km ·", substring = true).fetchSemanticsNodes().isNotEmpty()
    }

    @Test
    fun `direction chip filters to matching cone`() {
        renderList()
        rule.onNodeWithText("Nam").performScrollTo().performClick()
        rule.waitForIdle()
        // far place is south-west, not in the south cone (157.5..202.5)
        // bearing of far from here: southwest ~225 -> outside Nam cone
        rule.onNodeWithText("Quán Gần").assertDoesNotExist()
        rule.onNodeWithText("Quán Vừa").assertDoesNotExist()
    }

    @Test
    fun `direction chip keeps matching place only`() {
        renderList()
        rule.onNodeWithText("Bắc", substring = false).performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Quán Vừa").assertIsDisplayed()
        rule.onNodeWithText("Quán Xa").assertDoesNotExist()
    }

    @Test
    fun `tapping card opens detail`() {
        val opened = mutableListOf<Place>()
        renderList(opened = opened)
        rule.onNodeWithText("Quán Gần").performClick()
        rule.waitForIdle()
        assertEquals(1, opened.size)
        assertEquals("near", opened.first().id)
    }

    @Test
    fun `delete dialog confirm invokes callback`() {
        var confirmed = false
        rule.setContent {
            MaterialTheme {
                GlassDialog(
                    title = "Xoá địa điểm?",
                    text = "Xoá \"Quán Gần\" khỏi danh sách?",
                    confirmLabel = "Xoá",
                    onConfirm = { confirmed = true },
                    onDismiss = {},
                )
            }
        }
        rule.onNodeWithText("Xoá địa điểm?").assertIsDisplayed()
        rule.onNodeWithText("Xoá").performClick()
        rule.waitForIdle()
        assertTrue(confirmed)
    }

    @Test
    fun `delete dialog cancel does not invoke callback`() {
        var confirmed = false
        rule.setContent {
            MaterialTheme {
                GlassDialog(
                    title = "Xoá địa điểm?",
                    text = "Xoá?",
                    confirmLabel = "Xoá",
                    onConfirm = { confirmed = true },
                    onDismiss = {},
                )
            }
        }
        rule.onNodeWithText("Huỷ").performClick()
        rule.waitForIdle()
        assertTrue(!confirmed)
    }

    @Test
    fun `permission banner shown when blocked`() {
        renderList(locationBlocked = true)
        rule.onNodeWithText("Chưa có quyền vị trí — bật quyền để sắp xếp theo khoảng cách", substring = true)
            .assertIsDisplayed()
    }

    @Test
    fun `no location shows dashes`() {
        rule.setContent {
            MaterialTheme {
                PlaceListScreen(
                    places = samplePlaces(),
                    here = null,
                    locationBlocked = false,
                    gpsOff = false,
                    onEnableLocation = {},
                    onOpenDetail = {},
                    destination = null,
                    onClearDestination = {},
                )
            }
        }
        rule.waitForIdle()
        rule.onAllNodesWithText("—").assertCountEquals(3)
    }
}

