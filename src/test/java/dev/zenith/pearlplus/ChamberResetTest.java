package dev.zenith.pearlplus;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class ChamberResetTest {
    private final UUID player = UUID.randomUUID(), other = UUID.randomUUID(), oldPearl = UUID.randomUUID();
    private PearlPlusConfig configured() {
        var c = new PearlPlusConfig();
        c.autoLoad.assign(player,"Alex",new PearlEntry("crew","old"));
        c.autoDetect.remember("old",new PearlPlusConfig.AutoPearl(player,"crew","scope",1,2,3));
        c.autoDetect.remember("other",new PearlPlusConfig.AutoPearl(other,"crew","scope",4,5,6));
        c.autoDetect.remember("home",new PearlPlusConfig.AutoPearl(player,"home","scope",7,8,9));
        return c;
    }
    @Test void resetIgnoresOldPearlAndAcceptsFreshPearl() {
        var c=configured();
        assertTrue(c.clearChamber(player,"CREW",Set.of(oldPearl)));
        assertNull(c.autoDetect.get("old"));
        assertTrue(c.autoDetect.ignored(player,"crew",oldPearl));
        assertFalse(c.autoDetect.ignored(player,"crew",UUID.randomUUID()));
    }
    @Test void resetIsolatesOtherPlayersAndBases() {
        var c=configured(); c.clearChamber(player,"crew",Set.of(oldPearl));
        assertTrue(c.autoLoad.entries(player).isEmpty());
        assertNotNull(c.autoDetect.get("other")); assertNotNull(c.autoDetect.get("home"));
        assertFalse(c.autoDetect.ignored(other,"crew",oldPearl));
        assertFalse(c.autoDetect.ignored(player,"home",oldPearl));
    }
    @Test void resetStateSurvivesRestart() {
        var c=configured(); c.clearChamber(player,"crew",Set.of(oldPearl));
        var gson=new com.google.gson.Gson();
        var loaded=gson.fromJson(gson.toJson(c),PearlPlusConfig.class);
        assertNull(loaded.autoDetect.get("old"));
        assertTrue(loaded.autoDetect.ignored(player,"crew",oldPearl));
    }
    @Test void legacyBindingsRemainUsableAndOldBaseGrantsDoNotCreateChambers() {
        var gson = new com.google.gson.Gson();
        var json = "{'autoLoad':{'allowed':{'"+player+"':['crew=old']},'baseAccess':{'"+other+"':['crew']}}}";
        var cfg = gson.fromJson(json,PearlPlusConfig.class);
        assertEquals(List.of("crew=old"),cfg.autoLoad.entries(player));
        assertTrue(cfg.autoLoad.entries(other).isEmpty());
        cfg.autoLoad.assign(other,"Cloudy",new PearlEntry("crew","new"));
        assertEquals("new",LoadInput.parse("load crew").orElseThrow()
            .select(cfg.autoLoad.entries(other)).orElseThrow().target());
    }
}
