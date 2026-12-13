package com.shadow.cad

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.intent.Intents
import androidx.test.espresso.intent.Intents.intended
import androidx.test.espresso.intent.Intents.intending
import androidx.test.espresso.intent.matcher.IntentMatchers.hasAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.hamcrest.Matchers.allOf
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CadLineUiInstrumentedTest {
    private var scenario: ActivityScenario<MainActivity>? = null

    @Before
    fun setUp() {
        Intents.init()
        scenario = ActivityScenario.launch(MainActivity::class.java)
        onView(allOf(androidx.test.espresso.matcher.ViewMatchers.withText("رسم"))).perform(click())
        onView(androidx.test.espresso.matcher.ViewMatchers.withText("خط")).perform(click())
    }

    @After
    fun tearDown() {
        scenario?.close()
        Intents.release()
    }

    @Test
    fun lineDrawingSnapUndoClosePinchCancelAndDocumentPickerFlows() {
        lateinit var drawing: DrawingView
        scenario!!.onActivity { activity ->
            drawing = findDrawingView(activity.window.decorView)
            assertTrue(drawing.width > 0)
            assertTrue(drawing.height > 0)
        }

        val x1 = drawing.width * 0.25f
        val x2 = drawing.width * 0.75f
        val y1 = drawing.height * 0.45f
        val y2 = drawing.height * 0.70f

        tap(drawing, x1, y1) // choose chain start
        tap(drawing, x2, y1) // first segment
        tap(drawing, x2, y2) // second segment
        val twoSegments = drawing.exportJson()
        assertTrue(twoSegments.contains("line"))

        // The start of a new segment is close to the first segment midpoint.
        down(drawing, (x1 + x2) / 2f, y1 + 2f)
        assertEquals("منتصف", drawing.activeSnapLabel())
        cancel(drawing)

        clickText("تراجع مقطع")
        val afterUndo = drawing.exportJson()
        assertNotEquals(twoSegments, afterUndo)

        clickText("إغلاق")
        val afterClose = drawing.exportJson()
        assertNotEquals(afterUndo, afterClose)

        // Pinch pointer events must not add or alter CAD geometry.
        val beforePinch = drawing.exportJson()
        pinch(drawing, x1, y1, x2, y2)
        assertEquals(beforePinch, drawing.exportJson())

        // A canceled drag of a selected line restores its original geometry.
        scenario!!.onActivity { drawing.setTool(DrawingView.TOOL_SELECT) }
        val midX = (x1 + x2) / 2f
        down(drawing, midX, y1)
        move(drawing, midX + 24f, y1 + 18f)
        cancel(drawing)
        assertEquals(beforePinch, drawing.exportJson())

        // Save through the real UI and verify the provider received the complete CAD document.
        val savedSnapshot = drawing.exportJson()
        val documentUri = Uri.parse(TestDocumentProvider.CONTENT_URI)
        val grantedResult = Intent()
            .setData(documentUri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        intending(hasAction(Intent.ACTION_CREATE_DOCUMENT)).respondWith(
            Instrumentation.ActivityResult(Activity.RESULT_OK, grantedResult)
        )
        clickText("حفظ")
        intended(hasAction(Intent.ACTION_CREATE_DOCUMENT))
        val savedFile = TestDocumentProvider.readSavedDocument(
            InstrumentationRegistry.getInstrumentation().context
        )
        assertEquals(savedSnapshot, savedFile)

        // Replace the in-memory drawing with an empty document, then reopen the saved file via UI.
        drawing.importJson(
            """{"format":"shadow-cad","version":2,"currentLayer":"0","layers":[{"name":"0","color":-12303292,"visible":true}],"shapes":[]}"""
        )
        assertNotEquals(savedSnapshot, drawing.exportJson())
        intending(hasAction(Intent.ACTION_OPEN_DOCUMENT)).respondWith(
            Instrumentation.ActivityResult(Activity.RESULT_OK, grantedResult)
        )
        clickText("فتح")
        intended(hasAction(Intent.ACTION_OPEN_DOCUMENT))
        assertEquals(savedSnapshot, drawing.exportJson())
    }

    private fun clickText(value: String) {
        scenario!!.onActivity { activity ->
            val target = findTextView(activity.window.decorView, value)
            checkNotNull(target) { "Missing UI control: $value" }
            target.performClick()
        }
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
    }

    private fun findDrawingView(view: View): DrawingView {
        if (view is DrawingView) return view
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) {
                try {
                    return findDrawingView(view.getChildAt(index))
                } catch (_: NoSuchElementException) {
                    // Continue searching siblings.
                }
            }
        }
        throw NoSuchElementException("DrawingView was not found in the activity hierarchy.")
    }

    private fun findTextView(view: View, value: String): TextView? {
        if (view is TextView && view.text?.toString() == value) return view
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) {
                findTextView(view.getChildAt(index), value)?.let { return it }
            }
        }
        return null
    }

    private fun tap(view: View, x: Float, y: Float) {
        down(view, x, y)
        event(view, MotionEvent.ACTION_UP, x, y)
    }

    private fun down(view: View, x: Float, y: Float) = event(view, MotionEvent.ACTION_DOWN, x, y)

    private fun move(view: View, x: Float, y: Float) = event(view, MotionEvent.ACTION_MOVE, x, y)

    private fun cancel(view: View) = event(view, MotionEvent.ACTION_CANCEL, 0f, 0f)

    private fun event(view: View, action: Int, x: Float, y: Float) {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val now = SystemClock.uptimeMillis()
            val motion = MotionEvent.obtain(now, now, action, x, y, 0)
            view.dispatchTouchEvent(motion)
            motion.recycle()
        }
    }

    private fun pinch(view: View, x1: Float, y1: Float, x2: Float, y2: Float) {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val now = SystemClock.uptimeMillis()
            val properties = arrayOf(
                MotionEvent.PointerProperties().apply { id = 0; toolType = MotionEvent.TOOL_TYPE_FINGER },
                MotionEvent.PointerProperties().apply { id = 1; toolType = MotionEvent.TOOL_TYPE_FINGER }
            )
            fun coords(ax: Float, ay: Float, bx: Float, by: Float) = arrayOf(
                MotionEvent.PointerCoords().apply { x = ax; y = ay; pressure = 1f; size = 1f },
                MotionEvent.PointerCoords().apply { x = bx; y = by; pressure = 1f; size = 1f }
            )
            val first = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, 1, arrayOf(properties[0]), arrayOf(coords(x1, y1, x1, y1)[0]), 0, 0, 1f, 1f, 0, 0, 0, 0)
            view.dispatchTouchEvent(first)
            first.recycle()

            val pointerDown = MotionEvent.obtain(now, now + 5, MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), 2, properties, coords(x1, y1, x2, y2), 0, 0, 1f, 1f, 0, 0, 0, 0)
            view.dispatchTouchEvent(pointerDown)
            pointerDown.recycle()

            val move = MotionEvent.obtain(now, now + 20, MotionEvent.ACTION_MOVE, 2, properties, coords(x1 - 15f, y1, x2 + 15f, y2), 0, 0, 1f, 1f, 0, 0, 0, 0)
            view.dispatchTouchEvent(move)
            move.recycle()

            val pointerUp = MotionEvent.obtain(now, now + 30, MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), 2, properties, coords(x1 - 15f, y1, x2 + 15f, y2), 0, 0, 1f, 1f, 0, 0, 0, 0)
            view.dispatchTouchEvent(pointerUp)
            pointerUp.recycle()

            val finalUp = MotionEvent.obtain(now, now + 35, MotionEvent.ACTION_UP, x1 - 15f, y1, 0)
            view.dispatchTouchEvent(finalUp)
            finalUp.recycle()
        }
    }
}
