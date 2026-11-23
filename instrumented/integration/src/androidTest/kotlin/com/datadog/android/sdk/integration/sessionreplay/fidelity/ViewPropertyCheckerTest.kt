/*
 * Unless explicitly stated otherwise all files in this repository are licensed under the Apache License Version 2.0.
 * This product includes software developed at Datadog (https://www.datadoghq.com/).
 * Copyright 2016-Present Datadog, Inc.
 */

package com.datadog.android.sdk.integration.sessionreplay.fidelity

import android.graphics.Color
import android.graphics.Rect
import android.graphics.RectF
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

/**
 * Checks the property checker on hand-made views and wireframes, so that an issue it reports can be
 * blamed on the wireframe and a missing one cannot hide behind a checker that never fires.
 */
internal class ViewPropertyCheckerTest {

    // density is 2, so a dp is two pixels: the view is 100x30dp at (10, 20)dp
    private val frame = Rect(20, 40, 220, 100)
    private val tested = ViewPropertyChecker(density = DENSITY, resources = emptyMap())

    @Test
    fun reportsNothingWhenWireframeMatchesView() {
        // When
        val issues = tested.check(textView(), listOf(textWireframe()))

        // Then
        assertThat(issues).isEmpty()
    }

    @Test
    fun reportsBoundsThatAreOff() {
        // When
        val issues = tested.check(textView(), listOf(textWireframe(x = 14)))

        // Then
        assertThat(propertiesOf(issues)).contains("bounds")
    }

    @Test
    fun reportsDifferentText() {
        // When
        val issues = tested.check(textView(), listOf(textWireframe(text = "Other")))

        // Then
        assertThat(propertiesOf(issues)).containsOnly("text")
    }

    @Test
    fun reportsDifferentColor() {
        // When
        val issues = tested.check(textView(), listOf(textWireframe(color = "#00ff00ff")))

        // Then
        assertThat(propertiesOf(issues)).containsOnly("textColor")
    }

    @Test
    fun reportsDifferentTextSize() {
        // When
        val issues = tested.check(textView(), listOf(textWireframe(size = 18)))

        // Then
        assertThat(propertiesOf(issues)).containsOnly("textSize")
    }

    @Test
    fun reportsPaddingThatPutsTheTextBlockElsewhere() {
        // When the real block starts at the view's left edge, 5dp of padding moves it
        val issues = tested.check(textView(), listOf(textWireframe(paddingLeft = 5)))

        // Then
        assertThat(propertiesOf(issues)).containsOnly("textHorizontalAnchor")
    }

    @Test
    fun reportsBoxNarrowerThanTheTextItHolds() {
        // When the real text block is 20dp wide and the box leaves 19dp for it
        val issues = tested.check(textView(), listOf(textWireframe(width = 19)))

        // Then
        assertThat(propertiesOf(issues)).contains("textBoxTooNarrow")
    }

    @Test
    fun reportsBackgroundThatPaintsOutsideWhereTheViewPaintsIt() {
        // Given a view whose background is inset by 6dp at the top and bottom
        val inset = Rect(20, 52, 220, 88)
        val view = textView(backgroundInk = inset)

        // When the wireframe fills the whole view
        val issues = tested.check(view, listOf(textWireframe(backgroundColor = "#ff0000ff")))

        // Then
        assertThat(propertiesOf(issues)).containsOnly("backgroundInk")
    }

    @Test
    fun acceptsBackgroundThatPaintsWhereTheViewPaintsIt() {
        // Given
        val inset = Rect(20, 52, 220, 88)
        val view = textView(backgroundInk = inset)
        val background = JsonParser.parseString(
            """{"id":2,"type":"shape","x":10,"y":26,"width":100,"height":18,"shapeStyle":{"backgroundColor":"#ff0000ff"}}"""
        ).asJsonObject

        // When
        val issues = tested.check(view, listOf(background, textWireframe()))

        // Then
        assertThat(issues).isEmpty()
    }

    // region Internal

    private fun propertiesOf(issues: List<PropertyIssue>): List<String> = issues.map { it.property }

    private fun textView(backgroundInk: Rect? = null): ViewInfo {
        val text = TextProperties(
            text = TEXT,
            color = Color.rgb(RED, 0, 0),
            sizePx = SIZE_DP * DENSITY,
            block = RectF(frame.left.toFloat(), frame.top.toFloat(), frame.left + 40f, frame.top + 30f)
        )
        return ViewInfo(
            className = "TextView",
            wireframeId = ID,
            bounds = frame,
            properties = ViewProperties(frame, isTransformed = false, text = text, backgroundInk = backgroundInk)
        )
    }

    @Suppress("LongParameterList")
    private fun textWireframe(
        x: Int = 10,
        width: Int = 100,
        text: String = TEXT,
        color: String = "#ff0000ff",
        size: Int = SIZE_DP.toInt(),
        paddingLeft: Int = 0,
        backgroundColor: String? = null
    ): JsonObject {
        val shapeStyle = backgroundColor?.let { ""","shapeStyle":{"backgroundColor":"$it"}""" }.orEmpty()
        return JsonParser.parseString(
            """{"id":$ID,"type":"text","x":$x,"y":20,"width":$width,"height":30,"text":"$text",""" +
                """"textStyle":{"color":"$color","size":$size},""" +
                """"textPosition":{"padding":{"left":$paddingLeft},"alignment":{"horizontal":"left","vertical":"top"}}$shapeStyle}"""
        ).asJsonObject
    }

    // endregion

    private companion object {
        const val DENSITY = 2f
        const val ID = 1L
        const val TEXT = "Hello"
        const val SIZE_DP = 14f
        const val RED = 255
    }
}
