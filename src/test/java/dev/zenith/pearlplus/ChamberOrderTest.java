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
    @Test void cloudyClaimsAAndEavoxKeepsBAsMainAcrossReload() {
        var c=new PearlPlusConfig(); var e=UUID.randomUUID(); var cloudy=UUID.randomUUID();
        var a=new PearlPlusConfig.AutoPearl(e,"crew","s",1,2,3);
        c.autoDetect.remember("A",a); c.autoDetect.remember("B",new PearlPlusConfig.AutoPearl(e,"crew","s",4,5,6));
        c.autoLoad.allow(e,"Eavox",new PearlEntry("crew","A")); c.autoDetect.recordChamber(e,"crew","A","B");
        assertTrue(c.handoff("A",a,cloudy,"Cloudy")); assertFalse(c.handoff("A",a,cloudy,"Cloudy"));
        var g=new com.google.gson.Gson(); var saved=g.fromJson(g.toJson(c),PearlPlusConfig.class);
        assertEquals(List.of("crew=B"),saved.autoLoad.entries(e)); assertEquals(List.of("B"),saved.autoDetect.chambers(e,"crew"));
        assertEquals(List.of("crew=A"),saved.autoLoad.entries(cloudy)); assertEquals(cloudy,saved.autoDetect.get("A").owner());
    }
    @Test void latestWitnessedThrowGetsMixedChamberClaim() {
        var d=new AutoPearlDetector(); var a=new AutoPearlDetector.Owner(UUID.randomUUID(),"A"); var b=new AutoPearlDetector.Owner(UUID.randomUUID(),"B");
        var first=new AutoPearlDetector.Pearl(UUID.randomUUID(),1,1.5,2,3.5); var next=new AutoPearlDetector.Pearl(UUID.randomUUID(),2,1.5,2,3.5);
        d.captureOwner(first.uuid(),a); d.captureOwner(next.uuid(),b);
        AutoPearlDetector.Blocks blocks=(x,y,z)->y==2?"water":"oak_trapdoor";
        d.scan(List.of(next,first),Map.of(),id->true,blocks,0,(owner,id)->true,true);
        assertEquals(b,d.scan(List.of(next,first),Map.of(),id->true,blocks,6_000_000_000L,(owner,id)->true,true).getFirst().owner());
    }
    @Test void baseWideResetIgnoresOldPearlsEvenForNewlyObservedOwners() {
        var cfg=new PearlPlusConfig(); var pearl=UUID.randomUUID();
        cfg.autoDetect.resetPearls.put("crew",Set.of(pearl));
        assertTrue(cfg.autoDetect.ignored(UUID.randomUUID(),"crew",pearl));
        assertFalse(cfg.autoDetect.ignored(UUID.randomUUID(),"home",pearl));
        assertFalse(cfg.autoDetect.ignored(UUID.randomUUID(),"crew",UUID.randomUUID()));
    }
}
