/*
 * Unless explicitly stated otherwise all files in this repository are licensed under the Apache License Version 2.0.
 * This product includes software developed at Datadog (https://www.datadoghq.com/).
 * Copyright 2016-Present Datadog, Inc.
 */

package com.datadog.android.sdk.integration.sessionreplay.fidelity

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import com.datadog.android.sdk.integration.sessionreplay.fidelity.FidelityComparator.Cell
import com.datadog.android.sdk.integration.sessionreplay.fidelity.FidelityComparator.ErrorClass
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

/**
 * Checks the measuring instrument itself on synthetic images, so that a mismatch on a real screen
 * can be blamed on the SDK rather than on the comparator.
 */
internal class FidelityComparatorTest {

    private val region = Rect(0, 0, SIZE, SIZE)
    private val tested = FidelityComparator(blockSizePx = BLOCK)

    @Test
    fun reportsNothingWhenImagesAreIdentical() {
        // Given
        val screenshot = image { stripes(Rect(32, 32, 96, 96)) }
        val render = image { stripes(Rect(32, 32, 96, 96)) }

        // When
        val result = compare(screenshot, render)

        // Then
        assertThat(result.mismatchedBlockRatio).isEqualTo(0.0)
        assertThat(result.classCounts.values.sum()).isEqualTo(0)
    }

    @Test
    fun classifiesDisplacedLineAsOffsetWithItsDistance() {
        // Given a line that sits 8px lower in the render, across a block boundary
        val screenshot = image { line(y = 60) }
        val render = image { line(y = 68) }

        // When
        val result = compare(screenshot, render)

        // Then
        val displaced = result.cells.filter { it.errorClass != null }
        assertThat(displaced).isNotEmpty
        assertThat(displaced.map { it.errorClass }).containsOnly(ErrorClass.OFFSET)
        assertThat(displaced.map { it.offsetYPx }).containsOnly(DISPLACEMENT)
        assertThat(displaced.map { it.offsetXPx }).containsOnly(0)
    }

    @Test
    fun classifiesDetailOnlyOnTheScreenAsMissing() {
        // Given
        val screenshot = image { stripes(Rect(32, 32, 96, 96)) }
        val render = image { }

        // When
        val result = compare(screenshot, render)

        // Then
        assertThat(errorClassesOf(result)).contains(ErrorClass.MISSING).doesNotContain(ErrorClass.GHOST)
    }

    @Test
    fun classifiesDetailOnlyInTheRenderAsGhost() {
        // Given
        val screenshot = image { }
        val render = image { stripes(Rect(32, 32, 96, 96)) }

        // When
        val result = compare(screenshot, render)

        // Then
        assertThat(errorClassesOf(result)).contains(ErrorClass.GHOST).doesNotContain(ErrorClass.MISSING)
    }

    @Test
    fun classifiesFlatBlocksOfAnotherColorAsColor() {
        // Given
        val screenshot = image { }
        val render = image { fill(Rect(32, 32, 96, 96), Color.rgb(COLOR_RED, COLOR_GREEN, COLOR_BLUE)) }

        // When
        val result = compare(screenshot, render)

        // Then
        assertThat(errorClassesOf(result)).containsOnly(ErrorClass.COLOR)
    }

    @Test
    fun leavesOutBlocksThatChangedBetweenScreenshots() {
        // Given a 4x4 square that appears in the block at column 2, row 3
        val first = image { }
        val second = image { fill(Rect(2 * BLOCK + 4, 3 * BLOCK + 4, 2 * BLOCK + 8, 3 * BLOCK + 8), Color.WHITE) }

        // When
        val unstable = tested.unstableBlocks(first, second, region)

        // Then
        assertThat(unstable.indices.filter { unstable[it] }).containsExactly(3 * COLUMNS + 2)
    }

    // region Internal

    private fun compare(screenshot: Bitmap, render: Bitmap): FidelityComparator.Result {
        return tested.compare(
            screenshot = screenshot,
            render = render,
            region = region,
            unstable = BooleanArray(COLUMNS * COLUMNS),
            textRects = emptyList(),
            coverRects = emptyList()
        )
    }

    private fun errorClassesOf(result: FidelityComparator.Result): Set<ErrorClass> {
        return result.cells.mapNotNullTo(mutableSetOf()) { it.errorClass }
    }

    private fun image(draw: Canvas.() -> Unit): Bitmap {
        val bitmap = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(BACKGROUND)
        canvas.draw()
        return bitmap
    }

    private fun Canvas.fill(rect: Rect, color: Int) {
        drawRect(rect, Paint().apply { this.color = color })
    }

    private fun Canvas.line(y: Int) {
        fill(Rect(0, y, SIZE, y + LINE_THICKNESS), Color.WHITE)
    }

    private fun Canvas.stripes(area: Rect) {
        var x = area.left
        while (x < area.right) {
            fill(Rect(x, area.top, x + 2, area.bottom), Color.WHITE)
            x += 4
        }
    }

    // endregion

    private companion object {
        const val SIZE = 128
        const val BLOCK = 16
        const val COLUMNS = SIZE / BLOCK
        const val DISPLACEMENT = 8
        const val LINE_THICKNESS = 4
        const val COLOR_RED = 80
        const val COLOR_GREEN = 80
        const val COLOR_BLUE = 160
        val BACKGROUND = Color.rgb(48, 48, 48)
    }
}
