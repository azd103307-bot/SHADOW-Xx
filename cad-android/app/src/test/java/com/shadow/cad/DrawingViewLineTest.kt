package com.shadow.cad

import android.view.MotionEvent
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class DrawingViewLineTest {
    private var clock = 10L

    private fun view(): DrawingView =
        DrawingView(RuntimeEnvironment.getApplication()).apply {
            setTool(DrawingView.TOOL_LINE)
        }

    private fun tap(view: DrawingView, x: Float, y: Float) {
        val downTime = clock
        val down = MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN, x, y, 0)
        view.onTouchEvent(down)
        down.recycle()
        val upTime = downTime + 5
        val up = MotionEvent.obtain(downTime, upTime, MotionEvent.ACTION_UP, x, y, 0)
        view.onTouchEvent(up)
        up.recycle()
        clock += 10
    }

    private fun drag(view: DrawingView, fromX: Float, fromY: Float, toX: Float, toY: Float) {
        val downTime = clock
        val down = MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN, fromX, fromY, 0)
        view.onTouchEvent(down)
        down.recycle()
        val move = MotionEvent.obtain(downTime, downTime + 3, MotionEvent.ACTION_MOVE, toX, toY, 0)
        view.onTouchEvent(move)
        move.recycle()
        val up = MotionEvent.obtain(downTime, downTime + 5, MotionEvent.ACTION_UP, toX, toY, 0)
        view.onTouchEvent(up)
        up.recycle()
        clock += 10
    }

    private fun shapes(view: DrawingView) =
        JSONObject(view.exportJson()).getJSONArray("shapes")

    @Test
    fun drawsLineFromZeroToOneHundredAndSnapsToMidpoint() {
        val drawing = view()

        drag(drawing, 8f, 8f, 0f, 0f)
        drag(drawing, 108f, 8f, 100f, 0f)

        val all = shapes(drawing)
        assertEquals(1, all.length())
        val line = all.getJSONObject(0)
        assertEquals(0.0, line.getDouble("x1"), 0.001)
        assertEquals(0.0, line.getDouble("y1"), 0.001)
        assertEquals(100.0, line.getDouble("x2"), 0.001)
        assertEquals(0.0, line.getDouble("y2"), 0.001)

        val snapped = drawing.previewSnapPoint(52f, 2f)
        assertEquals(50.0, snapped.first.toDouble(), 0.001)
        assertEquals(0.0, snapped.second.toDouble(), 0.001)
        assertEquals("منتصف", drawing.activeSnapLabel())
    }

    @Test
    fun relativeCoordinatesUndoAndCloseWorkAsSeparateSegments() {
        val drawing = view()
        drawing.submitLineInput("0,0")
        drawing.submitLineInput("100,0")
        drawing.submitLineInput("@0,50")

        assertEquals(2, shapes(drawing).length())
        assertTrue(drawing.closeLine())
        assertEquals(3, shapes(drawing).length())

        assertTrue(drawing.undoLineSegment())
        assertEquals(2, shapes(drawing).length())
        assertTrue(drawing.undoLineSegment())
        assertEquals(1, shapes(drawing).length())

        drawing.submitLineInput("@10,0")
        val last = shapes(drawing).getJSONObject(1)
        assertEquals(100.0, last.getDouble("x1"), 0.001)
        assertEquals(0.0, last.getDouble("y1"), 0.001)
        assertEquals(110.0, last.getDouble("x2"), 0.001)
    }

    @Test
    fun absoluteAndPolarInputAreAcceptedAndInvalidInputIsRejected() {
        val drawing = view()
        drawing.submitLineInput("0,0")
        drawing.submitLineInput("100,0")
        drawing.submitLineInput("@100<90")

        val polar = shapes(drawing).getJSONObject(1)
        assertEquals(100.0, polar.getDouble("x1"), 0.001)
        assertEquals(-100.0, polar.getDouble("y2"), 0.01)

        var rejected = false
        try {
            drawing.submitLineInput("@NaN,3")
        } catch (_: IllegalArgumentException) {
            rejected = true
        }
        assertTrue(rejected)
    }

    @Test
    fun saveOpenRoundTripAndLegacyDesignRemainReadable() {
        val drawing = view()
        drawing.submitLineInput("-5,10")
        drawing.submitLineInput("95,10")
        val saved = drawing.exportJson()

        val reopened = DrawingView(RuntimeEnvironment.getApplication())
        reopened.importJson(saved)
        assertEquals(shapes(drawing).toString(), shapes(reopened).toString())

        val legacy = """{"format":"shadow-cad","version":2,"shapes":[{"type":"line","x1":1,"y1":2,"x2":3,"y2":4}]}"""
        reopened.importJson(legacy)
        assertEquals(1, shapes(reopened).length())
        assertEquals("0", shapes(reopened).getJSONObject(0).getString("layer"))
    }

    @Test
    fun cancelDoesNotCommitAnUnfinishedStartPoint() {
        val drawing = view()
        val downTime = clock
        val down = MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN, 20f, 20f, 0)
        drawing.onTouchEvent(down)
        down.recycle()
        val cancel = MotionEvent.obtain(downTime, downTime + 2, MotionEvent.ACTION_CANCEL, 35f, 35f, 0)
        drawing.onTouchEvent(cancel)
        cancel.recycle()

        assertEquals(0, shapes(drawing).length())
        drawing.submitLineInput("0,0")
        drawing.submitLineInput("100,0")
        assertEquals(1, shapes(drawing).length())
    }
}
