package dev.zenith.pearlplus;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class ChamberOrderTest {
    @Test void backupNeverReplacesMainAndResetOnlyClearsSelectedBase() {
        var cfg=new PearlPlusConfig(); var owner=UUID.randomUUID();
        cfg.autoDetect.recordChamber(owner,"crew","A","A");
        cfg.autoDetect.recordChamber(owner,"crew","A","B");
        cfg.autoDetect.recordChamber(owner,"crew","A","A");
        cfg.autoDetect.recordChamber(owner,"home","C","C");
        assertEquals(List.of("A","B"),cfg.autoDetect.chambers(owner,"CREW"));
        cfg.clearChamber(owner,"crew",false,Set.of());
        assertTrue(cfg.autoDetect.chambers(owner,"crew").isEmpty());
        assertEquals(List.of("C"),cfg.autoDetect.chambers(owner,"home"));
    }
    @Test void baseWideResetIgnoresOldPearlsEvenForNewlyObservedOwners() {
        var cfg=new PearlPlusConfig(); var pearl=UUID.randomUUID();
        cfg.autoDetect.resetPearls.put("crew",Set.of(pearl));
        assertTrue(cfg.autoDetect.ignored(UUID.randomUUID(),"crew",pearl));
        assertFalse(cfg.autoDetect.ignored(UUID.randomUUID(),"home",pearl));
        assertFalse(cfg.autoDetect.ignored(UUID.randomUUID(),"crew",UUID.randomUUID()));
    }
}
