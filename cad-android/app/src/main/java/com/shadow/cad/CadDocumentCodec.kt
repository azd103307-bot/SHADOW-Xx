package com.shadow.cad

import android.graphics.Color
import org.json.JSONArray
import org.json.JSONObject

internal data class CadDocumentData(
    val layers: List<CadLayer>,
    val shapes: List<CadShape>,
    val currentLayer: String
)

internal object CadDocumentCodec {
    fun encode(layers: List<CadLayer>, shapes: List<CadShape>, currentLayer: String): String {
        val root = JSONObject()
            .put("format", "shadow-cad")
            .put("version", 2)
            .put("currentLayer", currentLayer)

        val layerArray = JSONArray()
        layers.forEach { layer ->
            layerArray.put(
                JSONObject()
                    .put("name", layer.name)
                    .put("color", layer.color)
                    .put("visible", layer.visible)
            )
        }

        val shapeArray = JSONArray()
        shapes.forEach { shape ->
            shapeArray.put(
                JSONObject()
                    .put("type", shape.type)
                    .put("x1", shape.x1)
                    .put("y1", shape.y1)
                    .put("x2", shape.x2)
                    .put("y2", shape.y2)
                    .put("layer", shape.layer)
            )
        }

        return root.put("layers", layerArray).put("shapes", shapeArray).toString(2)
    }

    fun decode(json: String): CadDocumentData {
        val root = JSONObject(json)
        require(root.optString("format") == "shadow-cad") { "تنسيق ملف التصميم غير معروف." }

        val parsedLayers = mutableListOf<CadLayer>()
        val layerArray = root.optJSONArray("layers")
        if (layerArray != null) {
            for (index in 0 until layerArray.length()) {
                val item = layerArray.getJSONObject(index)
                val name = item.getString("name")
                require(name.isNotBlank()) { "اسم إحدى الطبقات فارغ." }
                require(parsedLayers.none { it.name == name }) { "اسم طبقة مكرر: $name" }
                parsedLayers.add(
                    CadLayer(
                        name,
                        item.optInt("color", Color.DKGRAY),
                        item.optBoolean("visible", true)
                    )
                )
            }
        }
        if (parsedLayers.isEmpty()) parsedLayers.add(CadLayer("0", Color.DKGRAY))

        val parsedShapes = mutableListOf<CadShape>()
        val shapeArray = root.optJSONArray("shapes") ?: JSONArray()
        for (index in 0 until shapeArray.length()) {
            val item = shapeArray.getJSONObject(index)
            val type = item.getString("type")
            require(type in setOf(DrawingView.TOOL_LINE, DrawingView.TOOL_RECT, DrawingView.TOOL_CIRCLE)) {
                "نوع شكل غير مدعوم في الملف: $type"
            }
            val layerName = item.optString("layer", "0")
            if (parsedLayers.none { it.name == layerName }) {
                parsedLayers.add(CadLayer(layerName, Color.DKGRAY))
            }
            parsedShapes.add(
                CadShape(
                    type,
                    item.getDouble("x1").toFloat(),
                    item.getDouble("y1").toFloat(),
                    item.getDouble("x2").toFloat(),
                    item.getDouble("y2").toFloat(),
                    layerName
                )
            )
        }

        val requestedLayer = root.optString("currentLayer", "0")
        val activeLayer = requestedLayer.takeIf { name ->
            parsedLayers.any { it.name == name && it.visible }
        } ?: parsedLayers.first().name

        return CadDocumentData(parsedLayers, parsedShapes, activeLayer)
    }
}
