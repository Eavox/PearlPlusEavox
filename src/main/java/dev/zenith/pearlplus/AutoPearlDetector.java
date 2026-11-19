package dev.zenith.pearlplus;

import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;

/** Bounded, once-per-second detection. No world mutations or block interactions. */
public final class AutoPearlDetector {
    public static final int MAX_TRACKED = 256;
    private static final long SETTLE_TIME = TimeUnit.SECONDS.toNanos(5);
    private final Map<UUID, Observation> observations = new HashMap<>();
    private long sequence;

    public record Position(int x, int y, int z) {}
    public record Owner(UUID uuid, String name) {}
    public record Pearl(UUID uuid, int ownerEntityId, double x, double y, double z) {}
    public record Candidate(UUID pearlUuid, Owner owner, Position trigger) {}
    public interface Blocks { String name(int x, int y, int z); }

    private static final class Observation {
        // Bind only on first sight. Never guess ownership from proximity or a reused entity ID.
        Owner owner;
        Owner remembered;
        Owner effectiveOwner() { return owner != null ? owner : remembered; }
        final long order;
        Position trigger;
        boolean witnessedSpawn;
        long since;
        double x, y, z;
        Observation(Owner owner, long order) { this.owner = owner; this.order = order; }
    }

    /** Called only with owner UUID evidence captured from this pearl's spawn packet. */
    public void captureOwner(UUID pearl, Owner owner) {
        if (pearl == null || owner == null || owner.uuid() == null) return;
        if (!observations.containsKey(pearl) && observations.size() >= MAX_TRACKED) return;
        var observation = observations.computeIfAbsent(pearl, id -> new Observation(owner, sequence++));
        observation.witnessedSpawn=true;
        if (observation.owner == null) observation.owner = owner;
    }
    public boolean ownedBy(UUID pearl, UUID player) { var observation=observations.get(pearl); return observation!=null && observation.effectiveOwner()!=null && player.equals(observation.effectiveOwner().uuid()); }
    public long unknownOwners() { return observations.values().stream().filter(o -> o.owner == null).count(); }
    public void forget(UUID pearl) { observations.remove(pearl); }
    public void clear() { observations.clear(); }

    public List<Candidate> scan(List<Pearl> pearls, Map<Integer, Owner> owners,
                                Predicate<UUID> whitelisted, Blocks blocks, long now) {
        return scan(pearls, owners, whitelisted, blocks, now, (owner, pearl) -> true);
    }

    public List<Candidate> scan(List<Pearl> pearls, Map<Integer, Owner> owners,
                                Predicate<UUID> whitelisted, Blocks blocks, long now, java.util.function.BiPredicate<UUID,UUID> selectable) {
        return scan(pearls,owners,whitelisted,blocks,now,selectable,false);
    }
    public List<Candidate> scan(List<Pearl> pearls, Map<Integer, Owner> owners, Predicate<UUID> whitelisted,
            Blocks blocks,long now,java.util.function.BiPredicate<UUID,UUID> selectable,boolean allowLatestClaim) {
        return scan(pearls, owners, whitelisted, blocks, now, selectable, allowLatestClaim, Map.of());
    }

    public List<Candidate> scan(List<Pearl> pearls, Map<Integer, Owner> owners, Predicate<UUID> whitelisted,
            Blocks blocks, long now, java.util.function.BiPredicate<UUID,UUID> selectable, boolean allowLatestClaim,
            Map<Position, Owner> rememberedOwners) {
        if (pearls.size() > MAX_TRACKED) {
            clear();
            return List.of();
        }
        Set<UUID> visible = new HashSet<>();
        Map<Position, List<Pearl>> byTrigger = new HashMap<>();
        for (Pearl pearl : pearls) {
            if (pearl.uuid() == null) continue;
            visible.add(pearl.uuid());
            Observation observation = observations.computeIfAbsent(pearl.uuid(),
                ignored -> new Observation(pearl.ownerEntityId() > 0 ? owners.get(pearl.ownerEntityId()) : null, sequence++));
            // A later tab-list name may replace a UUID fallback only for the same proven identity.
            var visibleOwner = owners.get(pearl.ownerEntityId());
            if (observation.owner != null && visibleOwner != null
                && observation.owner.uuid().equals(visibleOwner.uuid())) observation.owner = visibleOwner;
            observation.remembered = null;
            Position trigger = findTrigger(pearl, blocks).orElse(null);
            if (trigger == null) {
                observation.trigger = null;
                continue;
            }
            byTrigger.computeIfAbsent(trigger, ignored -> new ArrayList<>()).add(pearl);
            if (!trigger.equals(observation.trigger)
                || Math.abs(pearl.x() - observation.x) > 0.6
                || Math.abs(pearl.z() - observation.z) > 0.6
                || Math.abs(pearl.y() - observation.y) > 1.5) {
                observation.trigger = trigger;
                observation.since = now;
                observation.x = pearl.x();
                observation.y = pearl.y();
                observation.z = pearl.z();
            }
        }
        observations.keySet().retainAll(visible);
        List<Candidate> ready = new ArrayList<>();
        for (var entry : byTrigger.entrySet()) {
            if (entry.getValue().size() == 1) {
                var observation = observations.get(entry.getValue().getFirst().uuid());
                observation.remembered = rememberedOwners.get(entry.getKey());
            }
            Set<UUID> distinctOwners = new HashSet<>();
            boolean unknownOwner = false;
            for (Pearl pearl : entry.getValue()) {
                Owner owner = observations.get(pearl.uuid()).effectiveOwner();
                if (owner == null || owner.uuid() == null) unknownOwner = true;
                else distinctOwners.add(owner.uuid());
            }
            if (unknownOwner) continue;
            if (distinctOwners.size()!=1) {
                if (allowLatestClaim) {
                    var latest=entry.getValue().stream().max(Comparator.comparingLong(p->observations.get(p.uuid()).order)).orElseThrow();
                    var obs=observations.get(latest.uuid());
                    if(obs.witnessedSpawn && now-obs.since>=SETTLE_TIME && selectable.test(obs.owner.uuid(),latest.uuid()) && whitelisted.test(obs.owner.uuid()))
                        ready.add(new Candidate(latest.uuid(),obs.owner,entry.getKey()));
                }
                continue;
            }
            for (Pearl pearl : entry.getValue().stream()
                .sorted(Comparator.comparingLong(p -> observations.get(p.uuid()).order)).toList()) {
                Observation observation = observations.get(pearl.uuid());
                if (selectable.test(observation.effectiveOwner().uuid(), pearl.uuid()) && whitelisted.test(observation.effectiveOwner().uuid()) && now - observation.since >= SETTLE_TIME) {
                    ready.add(new Candidate(pearl.uuid(), observation.effectiveOwner(), entry.getKey()));
                    break;
                }
            }
        }
        ready.sort(Comparator.comparingLong(c -> observations.get(c.pearlUuid()).order));
        return ready;
    }

    public static Optional<Position> findTrigger(Pearl pearl, Blocks blocks) {
        if (!Double.isFinite(pearl.x()) || !Double.isFinite(pearl.y()) || !Double.isFinite(pearl.z()))
            return Optional.empty();
        int x = (int) Math.floor(pearl.x()), y = (int) Math.floor(pearl.y()), z = (int) Math.floor(pearl.z());
        boolean water = fluid(blocks.name(x, y, z)) || fluid(blocks.name(x, y - 1, z));
        if (!water) return Optional.empty();
        // Stop at the first trapdoor. In a double-trapdoor chamber, never choose the upper one.
        for (int blockY = y; blockY <= y + 2; blockY++) {
            String name = stripNamespace(blocks.name(x, blockY, z));
            if (name.endsWith("_trapdoor")) {
                if (name.equals("iron_trapdoor")) return Optional.empty(); // cannot right-click to toggle
                return Optional.of(new Position(x, blockY, z));
            }
            if (!name.equals("air") && !name.equals("cave_air") && !name.equals("void_air") && !fluid(name))
                return Optional.empty(); // solid/unknown block obscures the trigger
        }
        return Optional.empty();
    }

    private static boolean fluid(String name) {
        String normalized = stripNamespace(name);
        return normalized.equals("water") || normalized.equals("bubble_column");
    }

    private static String stripNamespace(String name) {
        if (name == null) return "unknown";
        return name.startsWith("minecraft:") ? name.substring("minecraft:".length()) : name;
    }
}
