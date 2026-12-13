package com.shadow.cad

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class DrawingViewLineTest {
    @Test
    fun drawsFromZeroToOneHundredAndSnapsToMidpoint() {
        val path = CadLinePath()
        path.begin(CadLinePoint(0f, 0f))
        val segment = path.append(CadLinePoint(100f, 0f))

        assertNotNull(segment)
        assertEquals(CadLinePoint(0f, 0f), segment!!.start)
        assertEquals(CadLinePoint(100f, 0f), segment.end)

        val snap = CadSnapResolver.resolve(
            52f, 2f, path.segments, emptyList(), 16f
        )
        assertNotNull(snap)
        assertEquals(CadLinePoint(50f, 0f), snap!!.point)
        assertEquals("منتصف", snap.label)
    }

    @Test
    fun relativeAndPolarInputAreParsedAndInvalidValuesRejected() {
        assertEquals(
            CadLineInput.Absolute(CadLinePoint(0f, 0f)),
            CadLineInputParser.parse("0,0")
        )
        assertEquals(
            CadLineInput.Relative(100f, 0f),
            CadLineInputParser.parse("@100,0")
        )
        assertEquals(
            CadLineInput.Polar(100f, 45f),
            CadLineInputParser.parse("@100<45")
        )
        assertEquals(
            CadLineInput.Absolute(CadLinePoint(100f, 50f)),
            CadLineInputParser.parse("١٠٠،٥٠")
        )
        assertEquals(
            CadLineInput.Relative(100f, 5.5f),
            CadLineInputParser.parse("@۱۰۰،۵٫۵")
        )

        val path = CadLinePath()
        path.submit("0,0")
        val absolute = path.submit("100,0").segment!!
        val relative = path.submit("@0,50").segment!!
        val polar = path.submit("@100<90").segment!!
        assertEquals(CadLinePoint(0f, 0f), absolute.start)
        assertEquals(CadLinePoint(100f, 0f), absolute.end)
        assertEquals(CadLinePoint(100f, -50f), relative.end)
        assertEquals(100f, polar.end.x, 0.01f)
        assertEquals(-150f, polar.end.y, 0.01f)

        assertThrows(IllegalArgumentException::class.java) {
            CadLineInputParser.parse("@NaN,3")
        }
        assertThrows(IllegalArgumentException::class.java) {
            CadLineInputParser.parse("0,Infinity")
        }
        assertThrows(IllegalArgumentException::class.java) {
            CadLineInputParser.parse("@-4<45")
        }
    }

    @Test
    fun closeConnectsToOriginAndEndsTheLineCommand() {
        val path = CadLinePath()
        path.submit("0,0")
        path.submit("100,0")
        path.submit("@0,50")

        val closing = path.close()
        assertNotNull(closing)
        assertEquals(CadLinePoint(100f, -50f), closing!!.start)
        assertEquals(CadLinePoint(0f, 0f), closing.end)
        assertEquals(3, path.segments.size)
        assertTrue(!path.isActive)
        assertNull(path.close())
    }

    @Test
    fun undoRestoresPreviousEndpointDuringAnActiveLineCommand() {
        val path = CadLinePath()
        path.submit("0,0")
        path.submit("100,0")
        path.submit("@0,50")

        assertNotNull(path.undo())
        assertEquals(CadLinePoint(100f, 0f), path.current)
        assertEquals(1, path.segments.size)

        assertNotNull(path.undo())
        assertEquals(CadLinePoint(0f, 0f), path.current)
        assertEquals(0, path.segments.size)
        assertTrue(path.isActive)
    }

    @Test
    fun separateSegmentsAndCircleCenterSnapRemainIndependent() {
        val path = CadLinePath()
        path.begin(CadLinePoint(0f, 0f))
        path.append(CadLinePoint(100f, 0f))
        path.append(CadLinePoint(100f, -50f))
        assertEquals(2, path.segments.size)

        val circleSnap = CadSnapResolver.resolve(
            204f, 198f, emptyList(), listOf(CadLinePoint(200f, 200f)), 16f
        )
        assertNotNull(circleSnap)
        assertEquals(CadLinePoint(200f, 200f), circleSnap!!.point)
        assertEquals("مركز", circleSnap.label)
    }

    @Test
    fun endpointSnapUsesEndLabelAndRespectsCaptureTolerance() {
        val line = CadLineSegment(CadLinePoint(0f, 0f), CadLinePoint(100f, 0f))

        val start = CadSnapResolver.resolve(
            3f, 2f, listOf(line), emptyList(), 8f
        )
        assertNotNull(start)
        assertEquals(CadLinePoint(0f, 0f), start!!.point)
        assertEquals("نهاية", start.label)

        val end = CadSnapResolver.resolve(
            98f, 1f, listOf(line), emptyList(), 8f
        )
        assertNotNull(end)
        assertEquals(CadLinePoint(100f, 0f), end!!.point)
        assertEquals("نهاية", end.label)

        val outside = CadSnapResolver.resolve(
            50f, 20f, listOf(line), emptyList(), 16f
        )
        assertNull(outside)
    }

    @Test
    fun adjacentLineSegmentsHaveIndependentHitRegions() {
        val horizontal = CadLineSegment(CadLinePoint(0f, 0f), CadLinePoint(100f, 0f))
        val vertical = CadLineSegment(CadLinePoint(100f, 0f), CadLinePoint(100f, -50f))

        assertTrue(CadLineHitTester.isNearSegment(50f, 2f, horizontal, 8f))
        assertTrue(CadLineHitTester.isNearSegment(98f, -25f, vertical, 8f))
        assertTrue(!CadLineHitTester.isNearSegment(50f, 2f, vertical, 8f))
        assertTrue(!CadLineHitTester.isNearSegment(98f, -25f, horizontal, 8f))
    }

    @Test
    fun savedDocumentRoundTripPreservesLineSegmentsAndLayers() {
        val layers = listOf(
            CadLayer("0", 0xff1b3043.toInt(), true),
            CadLayer("details", 0xff00897b.toInt(), true)
        )
        val shapes = listOf(
            CadShape(DrawingView.TOOL_LINE, 0f, 0f, 100f, 0f, "0"),
            CadShape(DrawingView.TOOL_LINE, 100f, 0f, 100f, -50f, "details")
        )

        val encoded = CadDocumentCodec.encode(layers, shapes, "details")
        val reopened = CadDocumentCodec.decode(encoded)

        assertEquals("details", reopened.currentLayer)
        assertEquals(layers, reopened.layers)
        assertEquals(shapes, reopened.shapes)
        assertEquals("details", reopened.shapes[1].layer)
    }

    @Test
    fun legacyDesignWithoutLayerArrayOpensOnDefaultLayerZero() {
        val legacy = """{"format":"shadow-cad","version":2,"shapes":[{"type":"line","x1":1,"y1":2,"x2":3,"y2":4}]}"""

        val reopened = CadDocumentCodec.decode(legacy)

        assertEquals(1, reopened.layers.size)
        assertEquals("0", reopened.layers[0].name)
        assertEquals(1, reopened.shapes.size)
        assertEquals("0", reopened.shapes[0].layer)
        assertEquals("0", reopened.currentLayer)
    }

    @Test
    fun documentCodecRejectsUnknownFormatAndUnsupportedShapeTypes() {
        assertThrows(IllegalArgumentException::class.java) {
            CadDocumentCodec.decode("""{"format":"other","shapes":[]}""")
        }
        assertThrows(IllegalArgumentException::class.java) {
            CadDocumentCodec.decode(
                """{"format":"shadow-cad","shapes":[{"type":"ellipse","x1":0,"y1":0,"x2":1,"y2":1}]}"""
            )
        }
    }

    @Test
    fun unfinishedOrAlreadyClosedPathsCannotCreateEmptySegments() {
        val path = CadLinePath()
        assertNull(path.close())
        assertNull(path.undo())
        path.begin(CadLinePoint(0f, 0f))
        assertNull(path.append(CadLinePoint(0f, 0f)))
        assertNull(path.close())
        assertTrue(path.isActive)
        path.finish()
        assertTrue(!path.isActive)
    }
}
