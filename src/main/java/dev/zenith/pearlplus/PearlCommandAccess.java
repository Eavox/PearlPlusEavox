package dev.zenith.pearlplus;

import java.util.UUID;
import java.util.function.Predicate;

/** Additional permission is limited to a verified, connected Minecraft client on the regular whitelist. */
public final class PearlCommandAccess {
    private PearlCommandAccess() {}
    public static boolean whitelistedClient(boolean clientSource, boolean connected, boolean loggedIn,
                                            UUID verifiedPlayer, Predicate<UUID> regularWhitelist) {
        return clientSource && connected && loggedIn && verifiedPlayer != null && regularWhitelist.test(verifiedPlayer);
    }
}
