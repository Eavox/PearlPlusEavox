package dev.zenith.pearlplus.module;

import com.zenith.util.config.Config.Client.Extra.PearlLoader.Pearl;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ArrivalWatchTest {
    private final Pearl chamber=new Pearl("A",0,60,0);
    private final ArrivalWatch.Point atChamber=new ArrivalWatch.Point(0.5,61,0.5);
    @Test void standingStillDoesNotConfirmAPull() {
        var watch=new ArrivalWatch(chamber,atChamber);
        assertFalse(watch.sample(atChamber,1));
    }
    @Test void arrivalCanPrecedeCallbackButEvidenceExpires() {
        var watch=new ArrivalWatch(chamber,null);
        assertTrue(watch.sample(atChamber,0));
        assertTrue(watch.sample(atChamber,1_000_000_000L));
        assertFalse(watch.sample(atChamber,4_000_000_000L));
    }
}
