package org.realscale.neoforge.client.clipmap;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ClipmapNearDetailRingTest {
    @Test
    void default128GridUsesTwoBlockRingAndMorphsToEightBlockParent() {
        GeometryClipmapLayout.Layout layout =
                GeometryClipmapLayout.forRenderDistanceChunks(10, 128).compute(0.0, 0.0);

        ClipmapNearDetailRing.Plan plan = ClipmapNearDetailRing.plan(layout);

        assertNotNull(plan);
        assertEquals(48, plan.innerHalfCells());
        assertEquals(1, plan.parentLevelIndex());
        assertEquals(8, plan.parentSpacingBlocks());
        assertEquals(4, plan.parentStepCells());
        assertEquals(16, plan.morphBandCells());

        GeometryClipmapLayout.Level detail = ClipmapNearDetailRing.level(layout, plan);
        assertEquals(2, detail.cellSpacingBlocks());
        assertEquals(256, detail.outerBounds().widthX() / 2L);
        assertEquals(layout.levels().get(0).innerBounds(), detail.innerBounds());
        assertFalse(ClipmapNearDetailRing.shouldRenderMainLevel(layout, 0, plan));
        assertTrue(ClipmapNearDetailRing.shouldRenderMainLevel(layout, 1, plan));
        assertEquals(32, ClipmapNearDetailRing.mainHoleRadiusCells(layout, 1, plan));
    }

    @Test
    void ringSkipsCoveredInnerLodsWhenMainGridIsShorter() {
        GeometryClipmapLayout.Layout layout =
                GeometryClipmapLayout.forRenderDistanceChunks(10, 64).compute(0.0, 0.0);

        ClipmapNearDetailRing.Plan plan = ClipmapNearDetailRing.plan(layout);

        assertNotNull(plan);
        assertEquals(2, plan.parentLevelIndex());
        assertEquals(16, plan.parentSpacingBlocks());
        assertEquals(8, plan.parentStepCells());
        assertEquals(32, plan.morphBandCells());
        assertFalse(ClipmapNearDetailRing.shouldRenderMainLevel(layout, 0, plan));
        assertFalse(ClipmapNearDetailRing.shouldRenderMainLevel(layout, 1, plan));
        assertTrue(ClipmapNearDetailRing.shouldRenderMainLevel(layout, 2, plan));
        assertEquals(16, ClipmapNearDetailRing.mainHoleRadiusCells(layout, 2, plan));
    }

    @Test
    void largerMainGridKeepsItsOuterPartAndUsesFourBlockParent() {
        GeometryClipmapLayout.Layout layout =
                GeometryClipmapLayout.forRenderDistanceChunks(10, 256).compute(0.0, 0.0);

        ClipmapNearDetailRing.Plan plan = ClipmapNearDetailRing.plan(layout);

        assertNotNull(plan);
        assertEquals(0, plan.parentLevelIndex());
        assertEquals(4, plan.parentSpacingBlocks());
        assertEquals(2, plan.parentStepCells());
        assertEquals(8, plan.morphBandCells());
        assertTrue(ClipmapNearDetailRing.shouldRenderMainLevel(layout, 0, plan));
        assertEquals(64, ClipmapNearDetailRing.mainHoleRadiusCells(layout, 0, plan));
    }

    @Test
    void detailRingIsDisabledWhenItCannotContributeVisibleResolution() {
        GeometryClipmapLayout.Layout coarseNear =
                GeometryClipmapLayout.forRenderDistanceChunks(4, 128).compute(0.0, 0.0);
        GeometryClipmapLayout.Layout longNear =
                GeometryClipmapLayout.forRenderDistanceChunks(15, 128).compute(0.0, 0.0);

        assertNull(ClipmapNearDetailRing.plan(coarseNear));
        assertNull(ClipmapNearDetailRing.plan(longNear));
    }
}
