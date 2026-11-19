package dev.zenith.pearlplus;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class PearlPlusConfig {
    public final RefillConfig refill = new RefillConfig();
    public static class RefillConfig {
        public volatile boolean enabled = true;
        public java.util.Set<UUID> asked = new java.util.HashSet<>();
        public synchronized boolean hasAsked(UUID player) { return asked != null && asked.contains(player); }
        public synchronized void markAsked(UUID player) {
            if (asked == null) asked = new java.util.HashSet<>();
            asked.add(player);
        }
        public synchronized void reset() { if (asked != null) asked.clear(); }
        public synchronized int count() { return asked == null ? 0 : asked.size(); }
        public static boolean shouldAsk(int stock, boolean declined) { return stock == 0 || (declined && stock > 0 && stock < 5); }
    }

    /** Clear the base binding, retaining other players and other bases. */
    public boolean clearChamber(UUID player, String base, boolean keepAccess, java.util.Set<UUID> visiblePearls) {
        synchronized (autoLoad) {
            boolean hadAccess = autoLoad.canAutoRegister(player, base);
            String name = autoLoad.displayName(player);
            boolean changed = autoLoad.deny(player, base);
            synchronized (autoDetect) {
                if (autoDetect.registered != null) changed |= autoDetect.registered.entrySet().removeIf(e ->
                    player.equals(e.getValue().owner()) && base.equalsIgnoreCase(e.getValue().alias()));
                if (autoDetect.ignoredPearls == null) autoDetect.ignoredPearls = new LinkedHashMap<>();
                autoDetect.chamberOrder.remove(player + "/" + base.toLowerCase(java.util.Locale.ROOT));
                autoDetect.ignoredPearls.put(player + "/" + base.toLowerCase(java.util.Locale.ROOT), new java.util.HashSet<>(visiblePearls));
            }
            if (keepAccess && hadAccess) autoLoad.allowBase(player, name, base);
            return changed;
        }
    }

    /** Move a registered trigger and its automatic command binding as one operation. */
    public boolean handoff(String target, AutoPearl previous, UUID next, String name) {
        synchronized (autoLoad) {
            synchronized (autoDetect) {
                if (!previous.equals(autoDetect.get(target)) || previous.owner().equals(next)) return false;
                String base=previous.alias();
                var nextMain=autoLoad.entries(next).stream().flatMap(v->PearlEntry.parse(v).stream())
                    .filter(e->e.alias().equalsIgnoreCase(base)).findFirst();
                if(nextMain.isPresent() && autoDetect.get(nextMain.get().target())==null) return false;
                // Preserve deliberate manual grants, including a second alias for this loader.
                for(var row:autoLoad.snapshot().entrySet()) for(String raw:row.getValue()) {
                    var e=PearlEntry.parse(raw);
                    if(e.isPresent() && e.get().target().equals(target) && !(row.getKey().equals(previous.owner()) && e.get().alias().equalsIgnoreCase(base))) return false;
                }
                var remaining=new ArrayList<>(autoDetect.chambers(previous.owner(),base));
                remaining.removeIf(id->{ var rec=autoDetect.get(id); return id.equals(target) || rec==null || !rec.owner().equals(previous.owner()) || !rec.scope().equals(previous.scope()) || !rec.alias().equalsIgnoreCase(base); });
                String oldName=autoLoad.displayName(previous.owner());
                boolean wasMain=autoLoad.entries(previous.owner()).stream().flatMap(v->PearlEntry.parse(v).stream()).anyMatch(e->e.alias().equalsIgnoreCase(base)&&e.target().equals(target));
                if(wasMain) {
                    autoLoad.removeAssignment(previous.owner(),base);
                    if(!remaining.isEmpty()) autoLoad.allow(previous.owner(),oldName,new PearlEntry(base,remaining.getFirst()));
                }
                autoDetect.chamberOrder.put(previous.owner()+"/"+base.toLowerCase(java.util.Locale.ROOT),remaining);
                if(nextMain.isEmpty()) autoLoad.allow(next,name,new PearlEntry(base,target));
                autoDetect.remember(target,new AutoPearl(next,base,previous.scope(),previous.x(),previous.y(),previous.z()));
                autoDetect.recordChamber(next,base,nextMain.map(PearlEntry::target).orElse(target),target);
                return true;
            }
        }
    }
    public final AutoLoadConfig autoLoad = new AutoLoadConfig();
    public static class AutoLoadConfig {
        public volatile boolean enabled = true;
        public volatile boolean allowNoiseAfterPearl = false;
        public volatile int publicChatDelaySeconds = 7;
        public volatile String publicPullMessage = "{player} has been pulled !";
        public Map<UUID, List<String>> allowed = new LinkedHashMap<>();
        public Map<UUID, String> playerNames = new LinkedHashMap<>();
        public Map<UUID, List<String>> baseAccess = new LinkedHashMap<>();

        public synchronized void allowBase(UUID uuid, String name, String base) {
            if (baseAccess == null) baseAccess = new LinkedHashMap<>();
            var bases = baseAccess.computeIfAbsent(uuid, ignored -> new ArrayList<>());
            if (bases.stream().noneMatch(b -> b.equalsIgnoreCase(base))) bases.add(base);
            rememberName(uuid, name);
        }

        public synchronized boolean hasExplicitBaseAccess(UUID uuid, String base) {
            return baseAccess != null && baseAccess.get(uuid) != null
                && baseAccess.get(uuid).stream().anyMatch(b -> b.equalsIgnoreCase(base));
        }

        public synchronized boolean canAutoRegister(UUID uuid, String base) {
            return hasExplicitBaseAccess(uuid, base) || entries(uuid).stream()
                .flatMap(v -> PearlEntry.parse(v).stream()).anyMatch(p -> p.alias().equalsIgnoreCase(base));
        }

        public synchronized Map<UUID, List<String>> accessSnapshot() {
            Map<UUID, List<String>> copy = new LinkedHashMap<>();
            if (baseAccess != null) baseAccess.forEach((id, bases) -> {
                if (id != null && bases != null) copy.put(id, new ArrayList<>(bases));
            });
            return copy;
        }

        public synchronized List<String> entries(UUID uuid) {
            if (allowed == null) allowed = new LinkedHashMap<>();
            var entries = allowed.get(uuid);
            return entries == null ? List.of() : new ArrayList<>(entries);
        }

        public synchronized Map<UUID, List<String>> snapshot() {
            Map<UUID, List<String>> copy = new LinkedHashMap<>();
            if (allowed != null) allowed.forEach((uuid, entries) -> {
                if (uuid != null) copy.put(uuid, entries == null ? List.of() : new ArrayList<>(entries));
            });
            return copy;
        }

        public synchronized void allow(UUID uuid, String name, PearlEntry pearl) {
            if (allowed == null) allowed = new LinkedHashMap<>();
            var entries = allowed.computeIfAbsent(uuid, ignored -> new ArrayList<>());
            for (int i = 0; i < entries.size(); i++) {
                if (PearlEntry.parse(entries.get(i)).map(p -> p.alias().equalsIgnoreCase(pearl.alias())).orElse(false)) {
                    entries.set(i, pearl.serialize());
                    rememberName(uuid, name);
                    return;
                }
            }
            entries.add(pearl.serialize());
            rememberName(uuid, name);
        }

        public synchronized boolean deny(UUID uuid, String alias) {
            boolean removedAccess = false;
            if (baseAccess != null && baseAccess.get(uuid) != null) {
                removedAccess = baseAccess.get(uuid).removeIf(b -> b.equalsIgnoreCase(alias));
                if (baseAccess.get(uuid).isEmpty()) baseAccess.remove(uuid);
            }
            return removeAssignment(uuid, alias) || removedAccess;
        }

        /** Updating a chamber must not revoke the owner's independent base grant. */
        public synchronized boolean removeAssignment(UUID uuid, String alias) {
            if (allowed == null) return false;
            var entries = allowed.get(uuid);
            if (entries == null) return false;
            boolean removed = entries.removeIf(value -> PearlEntry.parse(value)
                .map(p -> p.alias().equalsIgnoreCase(alias)).orElse(false));
            if (entries.isEmpty()) {
                allowed.remove(uuid);
                if (playerNames != null && (baseAccess == null || !baseAccess.containsKey(uuid))) playerNames.remove(uuid);
            }
            return removed;
        }

        public synchronized void rememberName(UUID uuid, String name) {
            if (playerNames == null) playerNames = new LinkedHashMap<>();
            playerNames.put(uuid, name);
        }

        public synchronized String displayName(UUID uuid) {
            return playerNames == null ? uuid.toString() : playerNames.getOrDefault(uuid, uuid.toString());
        }
    }

    public final AutoDetectConfig autoDetect = new AutoDetectConfig();
    public static final class AutoDetectConfig {
        public volatile boolean enabled = true;
        public volatile String baseName = "";
        public Map<String, java.util.Set<UUID>> ignoredPearls = new LinkedHashMap<>();
        public Map<String,List<String>> chamberOrder = new LinkedHashMap<>();
        public Map<String,java.util.Set<UUID>> resetPearls = new LinkedHashMap<>();
        public synchronized List<String> chambers(UUID player, String base) {
            return List.copyOf(chamberOrder.getOrDefault(player + "/" + base.toLowerCase(java.util.Locale.ROOT), List.of()));
        }
        public synchronized void recordChamber(UUID player,String base,String main,String target) {
            var list=chamberOrder.computeIfAbsent(player+"/"+base.toLowerCase(java.util.Locale.ROOT), k->new ArrayList<>());
            if(list.isEmpty()) list.add(main);
            if(!list.contains(target)) list.add(target);
        }
        public synchronized boolean ignored(UUID player, String base, UUID pearl) {
            if (base != null && resetPearls.getOrDefault(base,java.util.Set.of()).contains(pearl)) return true;
            if (ignoredPearls == null || base == null) return false;
            var ids = ignoredPearls.get(player + "/" + base.toLowerCase(java.util.Locale.ROOT));
            return ids != null && ids.contains(pearl);
        }
        // Remember registered chambers so restart/rethrow cannot undo an owner's pp deny.
        public Map<String, AutoPearl> registered = new ConcurrentHashMap<>();

        public synchronized AutoPearl get(String target) {
            return registered == null ? null : registered.get(target);
        }

        public synchronized int size() { return registered == null ? 0 : registered.size(); }

        public synchronized Map<String, AutoPearl> snapshot() {
            return registered == null ? Map.of() : new LinkedHashMap<>(registered);
        }

        public synchronized void remember(String target, AutoPearl pearl) {
            if (registered == null) registered = new ConcurrentHashMap<>();
            registered.put(target, pearl);
        }
    }

    public record AutoPearl(UUID owner, String alias, String scope, int x, int y, int z) {}
}
