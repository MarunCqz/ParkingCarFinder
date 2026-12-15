package com.parkingcarfinder.app.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import java.io.File

/** Generates local sample photos so the first launch can demonstrate the whole flow offline. */
object DemoPhotoFactory {
    private const val WIDTH = 1600
    private const val HEIGHT = 1000

    fun generate(outputDir: File): List<String> {
        outputDir.mkdirs()
        val first = File(outputDir, "demo_spot.jpg")
        val second = File(outputDir, "demo_lift.jpg")
        val third = File(outputDir, "demo_floor.jpg")
        writeJpeg(first) { drawSpotSign(it) }
        writeJpeg(second) { drawLiftHall(it) }
        writeJpeg(third) { drawFloorMarking(it) }
        return listOf(first.absolutePath, second.absolutePath, third.absolutePath)
    }

    private fun drawSpotSign(canvas: Canvas) {
        canvas.drawGradient(Color.rgb(37, 50, 67), Color.rgb(19, 29, 43), vertical = true)
        paint().apply {
            color = Color.rgb(254, 190, 58)
            canvas.drawRoundRect(170f, 135f, 1430f, 865f, 46f, 46f, this)
            color = Color.rgb(22, 34, 50)
            canvas.drawRoundRect(184f, 149f, 1416f, 851f, 36f, 36f, this)
            color = Color.rgb(254, 190f.toInt(), 58)
            textSize = 108f
            textAlign = Paint.Align.LEFT
            canvas.drawText("B2 层  /  C 区", 260f, 285f, this)
            color = Color.WHITE
            textSize = 245f
            textAlign = Paint.Align.CENTER
            canvas.drawText("C-128", 800f, 590f, this)
            color = Color.rgb(207, 221, 235)
            textSize = 74f
            canvas.drawText("3 号电梯厅  →", 800f, 735f, this)
        }
    }

    private fun drawLiftHall(canvas: Canvas) {
        canvas.drawGradient(Color.rgb(238, 232, 216), Color.rgb(207, 202, 190), vertical = true)
        paint().apply {
            color = Color.rgb(237, 240, 235)
            canvas.drawRect(0f, 0f, 1600f, 140f, this)
            color = Color.rgb(55, 101, 88)
            canvas.drawRoundRect(560f, 45f, 1040f, 170f, 26f, 26f, this)
            color = Color.WHITE
            textSize = 76f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            canvas.drawText("电梯厅  B2", 800f, 125f, this)
            color = Color.rgb(119, 124, 125)
            canvas.drawRect(460f, 250f, 1140f, 920f, this)
            color = Color.rgb(190, 190, 176)
            canvas.drawRect(490f, 275f, 787f, 920f, this)
            canvas.drawRect(813f, 275f, 1110f, 920f, this)
            color = Color.rgb(230, 231, 219)
            canvas.drawRoundRect(660f, 430f, 680f, 630f, 10f, 10f, this)
            canvas.drawRoundRect(920f, 430f, 940f, 630f, 10f, 10f, this)
            color = Color.rgb(254, 190, 58)
            canvas.drawCircle(800f, 205f, 25f, this)
            color = Color.rgb(30, 45, 60)
            textSize = 58f
            canvas.drawText("C 区 · 车位 C-128", 800f, 950f, this)
        }
    }

    private fun drawFloorMarking(canvas: Canvas) {
        canvas.drawGradient(Color.rgb(110, 115, 119), Color.rgb(73, 80, 86), vertical = true)
        repeat(16) { x ->
            repeat(10) { y ->
                paint().apply {
                    color = if ((x + y) % 2 == 0) Color.argb(10, 255, 255, 255) else Color.argb(8, 0, 0, 0)
                    canvas.drawCircle(x * 108f + 30f, y * 114f + 20f, 7f, this)
                }
            }
        }
        paint().apply {
            color = Color.rgb(246, 190, 58)
            strokeWidth = 34f
            style = Paint.Style.STROKE
            canvas.drawLine(120f, 225f, 120f, 900f, this)
            canvas.drawLine(1480f, 225f, 1480f, 900f, this)
            canvas.drawLine(120f, 225f, 1480f, 225f, this)
            style = Paint.Style.FILL
            color = Color.rgb(250, 190f.toInt(), 58)
            textSize = 250f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            canvas.drawText("C-128", 800f, 650f, this)
            color = Color.WHITE
            textSize = 72f
            canvas.drawText("B2 · C 区", 800f, 810f, this)
        }
    }

    private fun Canvas.drawGradient(top: Int, bottom: Int, vertical: Boolean) {
        val shader = if (vertical) {
            LinearGradient(0f, 0f, 0f, HEIGHT.toFloat(), top, bottom, Shader.TileMode.CLAMP)
        } else {
            LinearGradient(0f, 0f, WIDTH.toFloat(), 0f, top, bottom, Shader.TileMode.CLAMP)
        }
        drawRect(RectF(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat()), Paint().apply { this.shader = shader })
    }

    private fun paint() = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    private fun writeJpeg(file: File, draw: (Canvas) -> Unit) {
        val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        draw(Canvas(bitmap))
        file.outputStream().buffered().use { stream ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 90, stream)
        }
        bitmap.recycle()
    }
}
