package dev.zenith.pearlplus;

import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class MessageAndAccessTest {
    private final UUID player = UUID.randomUUID();
    @Test void publicAndWhisperMessagesEndWithTenAlphanumericCharacters() {
        for (String prefix : List.of("", "/w Eavox ", "/minecraft:msg Eavox ")) {
            String body = "Member of Divinity have been pulled";
            String result = MessageSuffix.append(prefix, body);
            assertTrue(result.startsWith(prefix + body + " "));
            assertTrue(result.substring(result.length()-10).matches("[A-Za-z0-9]{10}"));
        }
    }
    @Test void longWhisperKeepsItsPrefixAndFullSuffix() {
        String prefix="/w SixteenCharName1 ";
        String result=MessageSuffix.append(prefix,"x".repeat(400));
        assertEquals(256,result.length()); assertTrue(result.startsWith(prefix));
        assertTrue(result.substring(246).matches("[A-Za-z0-9]{10}"));
    }
    @Test void truncationDoesNotSplitUnicodeSurrogatePairs() {
        String result=MessageSuffix.append("", "x".repeat(244)+"\uD83D\uDE00"+"end");
        assertTrue(result.length()<=256); assertFalse(Character.isHighSurrogate(result.charAt(244)));
        assertTrue(result.substring(result.length()-10).matches("[A-Za-z0-9]{10}"));
    }
    @Test void repeatedMessagesReceiveFreshSuffixes() {
        var seen=new HashSet<String>();
        for(int i=0;i<100;i++) seen.add(MessageSuffix.append("", "repeat"));
        assertTrue(seen.size()>1);
    }
    @Test void verifiedRegularWhitelistClientCanManage() {
        assertTrue(PearlCommandAccess.whitelistedClient(true,true,true,player,Set.of(player)::contains));
    }
    @Test void unlistedClientCannotManageEvenIfAllowedToPullPearls() {
        var config=new PearlPlusConfig(); config.autoLoad.allowBase(player,"Alex","crew");
        assertTrue(config.autoLoad.canAutoRegister(player,"crew"));
        assertFalse(PearlCommandAccess.whitelistedClient(true,true,true,player,Set.<UUID>of()::contains));
    }
    @Test void remoteChatAndDisconnectedOrUnverifiedClientsCannotGainWhitelistAccess() {
        assertFalse(PearlCommandAccess.whitelistedClient(false,true,true,player,id->true));
        assertFalse(PearlCommandAccess.whitelistedClient(true,false,true,player,id->true));
        assertFalse(PearlCommandAccess.whitelistedClient(true,true,false,player,id->true));
        assertFalse(PearlCommandAccess.whitelistedClient(true,true,true,null,id->true));
    }
    @Test void whitelistRevocationTakesEffectOnNextCheck() {
        var whitelist=new HashSet<UUID>(); whitelist.add(player);
        assertTrue(PearlCommandAccess.whitelistedClient(true,true,true,player,whitelist::contains));
        whitelist.remove(player);
        assertFalse(PearlCommandAccess.whitelistedClient(true,true,true,player,whitelist::contains));
    }
}
