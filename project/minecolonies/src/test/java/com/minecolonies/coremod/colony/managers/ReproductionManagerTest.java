package com.minecolonies.coremod.colony.managers;

import org.junit.jupiter.api.Test;

import static com.minecolonies.api.entity.ai.statemachine.tickratestatemachine.TickRateConstants.MAX_TICKRATE;
import static org.junit.jupiter.api.Assertions.assertEquals;

class ReproductionManagerTest
{
    @Test
    void scalesByOccupancyBeforeIntegerDivision()
    {
        assertEquals(6000, ReproductionManager.nextInterval(12000, 5, 10));
        assertEquals(9000, ReproductionManager.nextInterval(12000, 3, 4));
        assertEquals(11999, ReproductionManager.nextInterval(12000, 999999, 1000000));
    }

    @Test
    void anEmptyFullOrVerySparseColonyNeverSpins()
    {
        assertEquals(12000, ReproductionManager.nextInterval(12000, 0, 0));
        assertEquals(12000, ReproductionManager.nextInterval(12000, 0, 20));
        assertEquals(12000, ReproductionManager.nextInterval(12000, 20, 20));
        assertEquals(12000, ReproductionManager.nextInterval(12000, 21, 20));
        assertEquals(MAX_TICKRATE, ReproductionManager.nextInterval(12000, 1, Integer.MAX_VALUE));
    }
}
