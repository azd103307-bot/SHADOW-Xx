package com.shadow.cad

import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

internal data class CadLinePoint(val x: Float, val y: Float)
internal data class CadLineSegment(val start: CadLinePoint, val end: CadLinePoint)
internal data class CadSnapTarget(val point: CadLinePoint, val label: String)

internal sealed class CadLineInput {
    data class Absolute(val point: CadLinePoint) : CadLineInput()
    data class Relative(val dx: Float, val dy: Float) : CadLineInput()
    data class Polar(val length: Float, val angleDegrees: Float) : CadLineInput()
}

internal object CadLineInputParser {
    private fun normalize(value: String): String = buildString {
        value.forEach { character ->
            when (character) {
                in '٠'..'٩' -> append(('0'.code + character.code - '٠'.code).toChar())
                in '۰'..'۹' -> append(('0'.code + character.code - '۰'.code).toChar())
                '،' -> append(',')
                '٫' -> append('.')
                '−' -> append('-')
                else -> if (!character.isWhitespace()) append(character)
            }
        }
    }

    fun parse(value: String): CadLineInput {
        val input = normalize(value.trim())
        require(input.isNotEmpty()) { "أدخل إحداثيات أو طولاً وزاوية." }

        val relative = input.startsWith("@")
        val body = if (relative) input.substring(1) else input
        if (body.contains("<")) {
            val parts = body.split('<')
            require(parts.size == 2) { "صيغة الطول والزاوية: @100<45." }
            val length = parts[0].toFloatOrNull()
                ?: throw IllegalArgumentException("الطول غير صالح.")
            val angle = parts[1].toFloatOrNull()
                ?: throw IllegalArgumentException("الزاوية غير صالحة.")
            require(length.isFinite() && length > 0f) { "الطول يجب أن يكون أكبر من صفر." }
            require(angle.isFinite()) { "الزاوية يجب أن تكون رقمًا صالحًا." }
            return CadLineInput.Polar(length, angle)
        }

        require(body.contains(',')) {
            "الصيغة: X,Y مطلق أو @dx,dy نسبي أو @الطول<الزاوية قطبي."
        }
        val parts = body.split(',')
        require(parts.size == 2) { "أدخل قيمتين فقط مفصولتين بفاصلة: X,Y." }
        val x = parts[0].toFloatOrNull()
            ?: throw IllegalArgumentException("قيمة X غير صالحة.")
        val y = parts[1].toFloatOrNull()
            ?: throw IllegalArgumentException("قيمة Y غير صالحة.")
        require(x.isFinite() && y.isFinite()) { "الإحداثيات يجب أن تكون أرقامًا محدودة." }
        return if (relative) CadLineInput.Relative(x, y) else CadLineInput.Absolute(CadLinePoint(x, y))
    }
}

internal data class CadLineInputResult(val message: String, val segment: CadLineSegment? = null)

internal class CadLinePath {
    var isActive: Boolean = false
        private set
    var origin: CadLinePoint? = null
        private set
    var current: CadLinePoint? = null
        private set

    private val pathSegments = mutableListOf<CadLineSegment>()
    val segments: List<CadLineSegment>
        get() = pathSegments.toList()

    fun submit(value: String): CadLineInputResult {
        return when (val input = CadLineInputParser.parse(value)) {
            is CadLineInput.Absolute -> {
                val point = CadLinePoint(input.point.x, if (input.point.y == 0f) 0f else -input.point.y)
                if (!isActive) {
                    begin(point)
                    CadLineInputResult(
                        "تم تحديد نقطة البداية المطلقة (${input.point.x},${input.point.y}). أدخل إحداثيات النهاية."
                    )
                } else {
                    val segment = append(point)
                        ?: throw IllegalArgumentException("نقطة النهاية مطابقة للبداية؛ أدخل نقطة مختلفة.")
                    CadLineInputResult(
                        "تم رسم المقطع إلى (${input.point.x},${input.point.y}).",
                        segment
                    )
                }
            }
            is CadLineInput.Relative -> {
                require(isActive) {
                    "الإحداثي النسبي يحتاج نقطة بداية. أدخل 0,0 أو أي نقطة مطلقة أولاً."
                }
                val currentPoint = current ?: throw IllegalStateException("نقطة البداية غير متاحة.")
                val segment = append(
                    CadLinePoint(currentPoint.x + input.dx, currentPoint.y - input.dy)
                ) ?: throw IllegalArgumentException("المقطع صفري الطول؛ أدخل إزاحة مختلفة عن (0,0).")
                CadLineInputResult("تم رسم مقطع نسبي @${input.dx},${input.dy}.", segment)
            }
            is CadLineInput.Polar -> {
                require(isActive) { "حدد نقطة البداية بإدخال مطلق مثل 0,0 أولاً." }
                val currentPoint = current ?: throw IllegalStateException("نقطة البداية غير متاحة.")
                val radians = Math.toRadians(input.angleDegrees.toDouble())
                val segment = append(
                    CadLinePoint(
                        currentPoint.x + cos(radians).toFloat() * input.length,
                        currentPoint.y - sin(radians).toFloat() * input.length
                    )
                ) ?: throw IllegalArgumentException("المقطع أقصر من الحد الأدنى للرسم.")
                CadLineInputResult(
                    "تم رسم مقطع بطول ${input.length} وزاوية ${input.angleDegrees}°.",
                    segment
                )
            }
        }
    }

    fun begin(point: CadLinePoint) {
        require(point.x.isFinite() && point.y.isFinite()) { "إحداثيات نقطة البداية غير صالحة." }
        pathSegments.clear()
        origin = point
        current = point
        isActive = true
    }

    fun append(point: CadLinePoint): CadLineSegment? {
        require(isActive) { "حدد نقطة البداية أولاً." }
        require(point.x.isFinite() && point.y.isFinite()) { "إحداثيات النهاية غير صالحة." }
        val start = current ?: throw IllegalStateException("نقطة بداية المسار غير متاحة.")
        if (distance(start, point) <= 0.01f) return null
        val segment = CadLineSegment(start, point)
        pathSegments.add(segment)
        current = point
        return segment
    }

    fun undo(): CadLineSegment? {
        if (!isActive || pathSegments.isEmpty()) return null
        val removed = pathSegments.removeAt(pathSegments.lastIndex)
        current = pathSegments.lastOrNull()?.end ?: origin
        return removed
    }

    fun close(): CadLineSegment? {
        if (!isActive || pathSegments.isEmpty()) return null
        val first = origin ?: return null
        val last = current ?: return null
        if (distance(last, first) <= 0.01f) return null
        val closing = append(first) ?: return null
        isActive = false
        return closing
    }

    fun finish() {
        isActive = false
        pathSegments.clear()
        origin = null
        current = null
    }

    private fun distance(a: CadLinePoint, b: CadLinePoint): Float =
        hypot((a.x - b.x).toDouble(), (a.y - b.y).toDouble()).toFloat()
}

internal object CadSnapResolver {
    fun resolve(
        x: Float,
        y: Float,
        lines: List<CadLineSegment>,
        circleCenters: List<CadLinePoint>,
        tolerance: Float
    ): CadSnapTarget? {
        if (!x.isFinite() || !y.isFinite() || !tolerance.isFinite() || tolerance <= 0f) return null
        var bestDistance = tolerance
        var best: CadSnapTarget? = null

        fun consider(point: CadLinePoint, label: String) {
            val distance = hypot((x - point.x).toDouble(), (y - point.y).toDouble()).toFloat()
            if (distance < bestDistance) {
                bestDistance = distance
                best = CadSnapTarget(point, label)
            }
        }

        lines.forEach { line ->
            consider(line.start, "نهاية")
            consider(line.end, "نهاية")
            consider(
                CadLinePoint(
                    (line.start.x + line.end.x) / 2f,
                    (line.start.y + line.end.y) / 2f
                ),
                "منتصف"
            )
        }
        circleCenters.forEach { consider(it, "مركز") }
        return best
    }
}

internal object CadLineHitTester {
    fun distanceToSegment(
        x: Float,
        y: Float,
        segment: CadLineSegment
    ): Float {
        val start = segment.start
        val end = segment.end
        val dx = end.x - start.x
        val dy = end.y - start.y
        val denominator = dx * dx + dy * dy
        val t = if (denominator == 0f) {
            0f
        } else {
            (((x - start.x) * dx + (y - start.y) * dy) / denominator).coerceIn(0f, 1f)
        }
        val nearestX = start.x + t * dx
        val nearestY = start.y + t * dy
        return hypot((x - nearestX).toDouble(), (y - nearestY).toDouble()).toFloat()
    }

    fun isNearSegment(
        x: Float,
        y: Float,
        segment: CadLineSegment,
        tolerance: Float
    ): Boolean {
        if (!x.isFinite() || !y.isFinite() || !tolerance.isFinite() || tolerance <= 0f) return false
        return distanceToSegment(x, y, segment) < tolerance
    }
}
