package org.enthusia.teleport.home;

import org.bukkit.ExplosionResult;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.*;

class BedExplosionTest {
    private final BedHomeManager beds = mock(BedHomeManager.class, CALLS_REAL_METHODS);

    @Test void windTriggersLeaveBedRecordsAlone() {
        checkResult(ExplosionResult.TRIGGER_BLOCK, 0);
    }

    @Test void keepLeavesBedRecordsAlone() {
        checkResult(ExplosionResult.KEEP, 0);
    }

    @Test void destructiveEventsStillInspectBeds() {
        checkResult(ExplosionResult.DESTROY, 1);
        checkResult(ExplosionResult.DESTROY_WITH_DECAY, 1);
    }

    private void checkResult(ExplosionResult result, int scans) {
        var entity = mock(EntityExplodeEvent.class);
        var block = mock(BlockExplodeEvent.class);
        when(entity.getExplosionResult()).thenReturn(result);
        when(block.getExplosionResult()).thenReturn(result);
        beds.onEntityExplosion(entity);
        beds.onBlockExplosion(block);
        verify(entity, times(scans)).blockList();
        verify(block, times(scans)).blockList();
    }
}
