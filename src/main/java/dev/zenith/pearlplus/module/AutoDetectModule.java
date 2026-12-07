package dev.zenith.pearlplus.module;

import com.github.rfresh2.EventConsumer;
import com.zenith.Proxy;
import com.zenith.cache.data.entity.EntityPlayer;
import com.zenith.event.client.ClientDisconnectEvent;
import com.zenith.event.client.ClientTickEvent;
import com.zenith.feature.player.World;
import com.zenith.module.api.Module;
import com.zenith.util.ChatUtil;
import com.zenith.util.config.Config.Client.Extra.PearlLoader.Pearl;
import dev.zenith.pearlplus.AutoPearlDetector;
import dev.zenith.pearlplus.AutoPearlNaming;
import dev.zenith.pearlplus.LoaderBinding;
import dev.zenith.pearlplus.PearlEntry;
import dev.zenith.pearlplus.PearlPlusConfig.AutoPearl;
import org.geysermc.mcprotocollib.protocol.data.game.entity.object.ProjectileData;
import org.geysermc.mcprotocollib.protocol.data.game.entity.type.EntityType;

import java.util.*;

import static com.github.rfresh2.EventConsumer.of;
import static com.zenith.Globals.*;
import static dev.zenith.pearlplus.PearlPlusPlugin.PLUGIN_CONFIG;

public class AutoDetectModule extends Module {
    private final AutoPearlDetector detector = new AutoPearlDetector();
    private int ticks;
    private final Map<String,Long> loadedSince = new HashMap<>();
    private volatile Set<String> ready = Set.of();
    private void clearReadiness() { loadedSince.clear(); ready = Set.of(); }

    private String scope;
    private volatile String scanStatus = "No scan yet";
    private volatile String registrationStatus = "";
    private String lastRegistrationError = "";

    public String status() {
        return "Plugin: " + PLUGIN_CONFIG.autoLoad.enabled
            + "; base: " + PLUGIN_CONFIG.autoDetect.baseName + "\n" + scanStatus + "\n" + registrationStatus;
    }

    private final Map<Integer,UUID> observedEntities = new HashMap<>();
    @Override public com.zenith.network.codec.PacketHandlerCodec registerClientPacketHandlerCodec() {
        return com.zenith.network.codec.PacketHandlerCodec.clientBuilder().setId("pearlplus-ownership").setPriority(-5)
            .state(org.geysermc.mcprotocollib.protocol.data.ProtocolState.GAME,
                com.zenith.network.codec.PacketHandlerStateCodec.clientBuilder()
                    .inbound(org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.spawn.ClientboundAddEntityPacket.class,
                        new com.zenith.network.codec.ClientEventLoopPacketHandler<org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.spawn.ClientboundAddEntityPacket, com.zenith.network.client.ClientSession>() {
                            @Override public boolean applyAsync(org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.spawn.ClientboundAddEntityPacket packet, com.zenith.network.client.ClientSession session) {
                                if (session == Proxy.getInstance().getClient()) captureSpawn(packet); return true;
                            }
                        })
                    .inbound(org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundRemoveEntitiesPacket.class,
                        new com.zenith.network.codec.ClientEventLoopPacketHandler<org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundRemoveEntitiesPacket, com.zenith.network.client.ClientSession>() {
                            @Override public boolean applyAsync(org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundRemoveEntitiesPacket packet, com.zenith.network.client.ClientSession session) {
                                if (session != Proxy.getInstance().getClient()) return true;
                                synchronized (AutoDetectModule.this) {
                                    for (int id:packet.getEntityIds()) { var uuid=observedEntities.remove(id); if(uuid!=null) detector.forget(uuid); }
                                }
                                return true;
                            }
                        }).build()).build();
    }
    private synchronized void captureSpawn(org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.spawn.ClientboundAddEntityPacket packet) {
        if(packet.getType()!=EntityType.ENDER_PEARL || !(packet.getData() instanceof ProjectileData data)) return;
        var prior=observedEntities.remove(packet.getEntityId()); if(prior!=null) detector.forget(prior);
        if(observedEntities.size()>=AutoPearlDetector.MAX_TRACKED) return;
        observedEntities.put(packet.getEntityId(),packet.getUuid());
        var owner=CACHE.getEntityCache().get(data.getOwnerId());
        if(owner instanceof EntityPlayer && owner.getUuid()!=null) {
            String name=CACHE.getTabListCache().get(owner.getUuid()).map(p->p.getName()).orElse(PLUGIN_CONFIG.autoLoad.displayName(owner.getUuid()));
            detector.captureOwner(packet.getUuid(),new AutoPearlDetector.Owner(owner.getUuid(),name));
        }
    }

    @Override public boolean enabledSetting() {
        return PLUGIN_CONFIG.autoLoad.enabled;
    }

    @Override public List<EventConsumer<?>> registerEvents() {
        return List.of(of(ClientTickEvent.class, event -> scanTick()),
            of(ClientDisconnectEvent.class, event -> reset()));
    }

    @Override public void onDisable() { reset(); }

    private final Map<UUID,dev.zenith.pearlplus.EmptyPearlTimer> reminders=new HashMap<>();
    private void clearReminders() { reminders.values().forEach(t->t.uncertain()); reminders.clear(); }
    private synchronized void reset() {
        clearReminders();
        clearReadiness(); livePearls=Map.of(); scanScope=null;
        detector.clear();
        observedEntities.clear();
        ticks = 0;
        scope = null;
        scanStatus = "Waiting for a fresh scan";
    }

    public synchronized boolean clearChamber(UUID player, String base) {
        MODULE.get(AutoLoadModule.class).cancelPlayer(player, base);
        var visible = new HashSet<UUID>();
        for (var entity : CACHE.getEntityCache().getEntities().values()) {
            if (entity.getEntityType() == EntityType.ENDER_PEARL && entity.getUuid() != null)
                visible.add(entity.getUuid());
        }
        if(base.equalsIgnoreCase(PLUGIN_CONFIG.autoDetect.baseName)) { var timer=reminders.remove(player); if(timer!=null) timer.uncertain(); }
        boolean changed = PLUGIN_CONFIG.clearChamber(player, base, visible);
        // Keep ownership observations for unrelated pearls, including owners outside render range.
        scanStatus = "Chamber reset; waiting for a fresh scan";
        saveConfigAsync();
        return changed;
    }

    public synchronized void setBase(String base) {
        PLUGIN_CONFIG.autoDetect.baseName = base;
        reset();
    }

    public static String currentScope() {
        return CONFIG.client.server.address + ":" + CONFIG.client.server.port
            + "/" + World.getCurrentDimension().name();
    }

    private synchronized void scanTick() {
        if (!enabledSetting() || AutoPearlNaming.baseAlias(PLUGIN_CONFIG.autoDetect.baseName) == null
            || !Proxy.getInstance().isConnected() || Proxy.getInstance().isInQueue()) return;
        if (++ticks < 20) return;
        ticks = 0;
        if (scanTime != 0 && System.nanoTime()-scanTime > 2_000_000_000L) {
            clearReadiness();
            reminders.values().forEach(timer -> timer.uncertain());
        }
        String currentScope = currentScope();
        if (!Objects.equals(scope, currentScope)) {
            if (scope != null) { clearReadiness(); clearReminders(); detector.clear(); observedEntities.clear(); }
            scope = currentScope;
        }
        var pearls = new ArrayList<AutoPearlDetector.Pearl>();
        var owners = new HashMap<Integer, AutoPearlDetector.Owner>();
        for (var entity : CACHE.getEntityCache().getEntities().values()) {
            if (entity instanceof EntityPlayer && entity.getUuid() != null) {
                String name = CACHE.getTabListCache().get(entity.getUuid())
                    .map(p -> p.getName()).orElse(PLUGIN_CONFIG.autoLoad.displayName(entity.getUuid()));
                if (name != null && !name.isBlank())
                    owners.put(entity.getEntityId(), new AutoPearlDetector.Owner(entity.getUuid(), name));
            } else if (entity.getEntityType() == EntityType.ENDER_PEARL && !entity.isRemoved()) {
                int ownerId = entity.getObjectData() instanceof ProjectileData data ? data.getOwnerId() : 0;
                pearls.add(new AutoPearlDetector.Pearl(entity.getUuid(), ownerId,
                    entity.getX(), entity.getY(), entity.getZ()));
                if (pearls.size() > AutoPearlDetector.MAX_TRACKED) {
                    clearReadiness(); detector.clear();
                    livePearls=Map.of(); scanTime=0;
                    reminders.values().forEach(t->t.uncertain());
                    scanStatus = "Detection paused: more than 256 visible pearls";
                    return;
                }
            }
        }
        String base = AutoPearlNaming.baseAlias(PLUGIN_CONFIG.autoDetect.baseName);
        var permissions = PLUGIN_CONFIG.autoLoad.snapshot();
        var saved = PLUGIN_CONFIG.autoDetect.snapshot();
        var index = index(saved, permissions);
        var memory = new HashMap<AutoPearlDetector.Position,AutoPearlDetector.Owner>();
        var warmed = new HashSet<String>();
        long now = System.nanoTime();
        loadedSince.keySet().retainAll(saved.keySet());
        saved.forEach((id, chamber) -> {
            if (!scope.equals(chamber.scope()) || !base.equalsIgnoreCase(chamber.alias())
                || !World.isChunkLoadedBlockPos(chamber.x(),chamber.z())) { loadedSince.remove(id); return; }
            long start = loadedSince.computeIfAbsent(id, key -> now);
            if (now-start >= java.util.concurrent.TimeUnit.SECONDS.toNanos(6)) warmed.add(id);
            memory.put(new AutoPearlDetector.Position(chamber.x(), chamber.y(), chamber.z()),
                new AutoPearlDetector.Owner(chamber.owner(),PLUGIN_CONFIG.autoLoad.displayName(chamber.owner())));
        });
        ready = Set.copyOf(warmed);
        var candidates = detector.scan(pearls, owners,
            (x,y,z) -> World.isChunkLoadedBlockPos(x,z) ? World.getBlock(x,y,z).name() : null,
            System.nanoTime(), (owner,id) -> !PLUGIN_CONFIG.autoDetect.ignored(owner,base,id),false,memory);
        var live = new HashMap<String,Set<UUID>>();
        boolean changed = false;
        for (var c : candidates) {
            var owner=c.owner(); var pos=c.trigger();
            var resolved=index.resolve(AutoPearlNaming.target(scope,owner.uuid(),pos),owner.uuid(),scope,pos);
            if(resolved.error()!=null) {
                if(!changed) changed=MODULE.get(AutoLoadModule.class).registerWhenIdle(() -> claimOccupiedPosition(c,base));
                continue;
            }
            String target=resolved.target();
            var ids=new LinkedHashSet<UUID>();
            for(var entity:pearls) if((int)Math.floor(entity.x())==pos.x() && (int)Math.floor(entity.z())==pos.z()
                && (int)Math.floor(entity.y())<=pos.y() && (int)Math.floor(entity.y())>=pos.y()-2
                && detector.ownedBy(entity.uuid(),owner.uuid()) && !PLUGIN_CONFIG.autoDetect.ignored(owner.uuid(),base,entity.uuid())) ids.add(entity.uuid());
            live.put(target,Set.copyOf(ids));
            if(PLUGIN_CONFIG.autoDetect.chambers(owner.uuid(),base).contains(target)) continue;
            if(!changed && MODULE.get(AutoLoadModule.class).registerWhenIdle(() -> register(c))) changed=true;
        }
        livePearls=Map.copyOf(live); scanScope=scope; scanTime=System.nanoTime();
        scanStatus="Visible pearls: "+pearls.size()+"; settled chambers: "+candidates.size()+"; unknown owners: "+detector.unknownOwners();
        updateReminders(base, live.keySet(), pearls, changed ? PLUGIN_CONFIG.autoDetect.snapshot() : saved);
        if(changed) saveConfigAsync();
    }
    private void updateReminders(String base,Set<String> live,List<AutoPearlDetector.Pearl> pearls,Map<String,AutoPearl> saved) {
        var occupied=new HashSet<UUID>();
        for(String target:live) { var record=saved.get(target); if(record!=null && base.equalsIgnoreCase(record.alias()) && scope.equals(record.scope())) occupied.add(record.owner()); }
        for(UUID player:occupied) reminders.computeIfAbsent(player,id->new dev.zenith.pearlplus.EmptyPearlTimer()).occupied();
        for (var chamber : saved.values()) {
            if (scope.equals(chamber.scope()) && base.equalsIgnoreCase(chamber.alias()))
                reminders.computeIfAbsent(chamber.owner(), id -> {
                    var timer = new dev.zenith.pearlplus.EmptyPearlTimer();
                    timer.occupied();
                    return timer;
                });
        }
        if(reminders.isEmpty()) return;
        var uncertain=new HashSet<UUID>();
        // An unloaded chamber, an ambiguous projectile, or one still settling cannot prove emptiness.
        var columns=new HashMap<Long,List<Integer>>();
        for(var pearl:pearls) {
            int x=(int)Math.floor(pearl.x()), z=(int)Math.floor(pearl.z());
            columns.computeIfAbsent(((long)x<<32) ^ (z & 0xffffffffL),k->new ArrayList<>()).add((int)Math.floor(pearl.y()));
        }
        for(var entry:saved.entrySet()) {
            var chamber = entry.getValue();
            if(!base.equalsIgnoreCase(chamber.alias()) || !scope.equals(chamber.scope()) || occupied.contains(chamber.owner())) continue;
            long column=((long)chamber.x()<<32) ^ (chamber.z() & 0xffffffffL);
            if(!ready.contains(entry.getKey()) || columns.getOrDefault(column,List.of()).stream().anyMatch(y->y<=chamber.y() && y>=chamber.y()-2)) uncertain.add(chamber.owner());
        }
        long now=System.nanoTime();
        reminders.forEach((player,timer)->{
            if(occupied.contains(player)) return;
            if(uncertain.contains(player)) { timer.uncertain(); return; }
            var valid=timer.empty(now);
            if(valid!=null) MODULE.get(AutoLoadModule.class).remind(player,base,PLUGIN_CONFIG.autoLoad.displayName(player),valid);
        });
    }
    public int visibleCount(String target) { return livePearls.getOrDefault(target,Set.of()).size(); }
    private volatile Map<String,Set<UUID>> livePearls=Map.of();
    private volatile long scanTime;
    private volatile String scanScope;
    public String choose(UUID owner, PearlEntry main) {
        var config=PLUGIN_CONFIG.autoDetect;
        var preferred=config.get(main.target());
        if(preferred==null) return main.target(); // existing manual loader
        for (String target : config.chambers(owner, main.alias())) {
            var state = chamberState(owner,target);
            if (state == ChamberState.PRESENT) return target;
            if (target.equals(main.target()) && state == ChamberState.UNKNOWN) return null;
        }
        return null;
    }

    enum ChamberState { PRESENT, EMPTY, UNKNOWN }
    ChamberState chamberState(UUID owner, String target) {
        var c = PLUGIN_CONFIG.autoDetect.get(target);
        if (c == null || !owner.equals(c.owner()) || !currentScope().equals(c.scope())
            || !currentScope().equals(scanScope) || !ready.contains(target)
            || System.nanoTime()-scanTime > 2_000_000_000L || !World.isChunkLoadedBlockPos(c.x(),c.z()))
            return ChamberState.UNKNOWN;
        var known = livePearls.getOrDefault(target,Set.of());
        boolean present = false;
        for (var entity : CACHE.getEntityCache().getEntities().values()) {
            if (entity.getEntityType()!=EntityType.ENDER_PEARL || entity.isRemoved()
                || (int)Math.floor(entity.getX())!=c.x() || (int)Math.floor(entity.getZ())!=c.z()) continue;
            int y=(int)Math.floor(entity.getY());
            if (y>c.y() || y<c.y()-2) continue;
            if (!known.contains(entity.getUuid())) return ChamberState.UNKNOWN;
            present = true;
        }
        return present ? ChamberState.PRESENT : ChamberState.EMPTY;
    }
    public synchronized int resetAll(String base) {
        clearReminders();
        var config=PLUGIN_CONFIG; var players=new HashSet<UUID>();
        config.autoDetect.snapshot().values().stream().filter(c->c.alias().equalsIgnoreCase(base)).forEach(c->players.add(c.owner()));
        config.autoLoad.snapshot().forEach((id,list)->{if(list.stream().flatMap(v->PearlEntry.parse(v).stream()).anyMatch(e->e.alias().equalsIgnoreCase(base))) players.add(id);});
        // Nothing to clear: leave the pearl exclusions untouched so fresh pearls still register.
        if(players.isEmpty()) return 0;
        var visible=new HashSet<UUID>();
        for(var e:CACHE.getEntityCache().getEntities().values()) if(e.getEntityType()==EntityType.ENDER_PEARL) visible.add(e.getUuid());
        synchronized(config.autoDetect) { config.autoDetect.resetPearls.put(base,visible); }
        int cleared=0;
        for(var id:players) { MODULE.get(AutoLoadModule.class).cancelPlayer(id,base); if(config.clearChamber(id,base,Set.of())) cleared++; }
        livePearls=Map.of(); saveConfigAsync(); return cleared;
    }

    private boolean claimOccupiedPosition(AutoPearlDetector.Candidate candidate,String base) {
        var pos=candidate.trigger();
        var loaders=CONFIG.client.extra.pearlLoader.pearls.stream().filter(l->l.x()==pos.x() && l.y()==pos.y() && l.z()==pos.z()).toList();
        if(loaders.size()!=1) return false;
        String target=loaders.getFirst().id();
        var previous=PLUGIN_CONFIG.autoDetect.get(target);
        if(!ready.contains(target) || !target.startsWith("auto-") || previous==null || !scope.equals(previous.scope()) || !base.equalsIgnoreCase(previous.alias())
            || previous.x()!=pos.x() || previous.y()!=pos.y() || previous.z()!=pos.z()) return false;
        // Read the name first: handoff drops the previous owner's saved name once they have no chambers left.
        String previousName=PLUGIN_CONFIG.autoLoad.displayName(previous.owner());
        if(!PLUGIN_CONFIG.handoff(target,previous,candidate.owner().uuid(),candidate.owner().name())) return false;
        MODULE.get(AutoLoadModule.class).whisper(candidate.owner().uuid(),base,candidate.owner().name(),
            "Your pearl is saved at " + base + ". This chamber previously belonged to " + previousName + ".");
        return true;
    }
    private LoaderBinding.Index index(Map<String, AutoPearl> saved, Map<UUID,List<String>> permissions) {
        return new LoaderBinding.Index(CONFIG.client.extra.pearlLoader.pearls.stream().map(p -> new LoaderBinding.Loader(p.id(),
            new AutoPearlDetector.Position(p.x(), p.y(), p.z()))).toList(), saved, permissions);
    }
    private LoaderBinding.Result binding(AutoPearlDetector.Candidate c) {
        return index(PLUGIN_CONFIG.autoDetect.snapshot(), PLUGIN_CONFIG.autoLoad.snapshot())
            .resolve(AutoPearlNaming.target(scope,c.owner().uuid(),c.trigger()),c.owner().uuid(),scope,c.trigger());
    }
    private boolean register(AutoPearlDetector.Candidate candidate) {
        var config = PLUGIN_CONFIG;
        var owner = candidate.owner();
        var pos = candidate.trigger();

        synchronized (config.autoLoad) {
            String alias = AutoPearlNaming.baseAlias(config.autoDetect.baseName);
            if (alias == null || config.autoDetect.ignored(owner.uuid(),alias,candidate.pearlUuid())) return false;
            var resolved = binding(candidate);
            if (resolved.error() != null) return false;
            String target = resolved.target();
            var existing = config.autoDetect.get(target);
            if(existing==null && config.autoDetect.size()>=AutoPearlDetector.MAX_TRACKED) return false;
            var main=config.autoLoad.entries(owner.uuid()).stream().flatMap(v->PearlEntry.parse(v).stream()).filter(e->e.alias().equalsIgnoreCase(alias)).findFirst();
            // A fresh automatic chamber replaces a legacy manual binding for this base.
            main = main.filter(entry -> config.autoDetect.get(entry.target()) != null);
            if(existing!=null && !alias.equalsIgnoreCase(existing.alias())) return false;
            if(resolved.create()) CONFIG.client.extra.pearlLoader.pearls.add(new Pearl(target,pos.x(),pos.y(),pos.z()));
            if(main.isEmpty()) config.autoLoad.assign(owner.uuid(),owner.name(),new PearlEntry(alias,target));
            config.autoDetect.remember(target,new AutoPearl(owner.uuid(),alias,scope,pos.x(),pos.y(),pos.z()));
            config.autoDetect.recordChamber(owner.uuid(),alias,main.map(PearlEntry::target).orElse(target),target);
            if(main.isPresent() && !main.get().target().equals(target)) {
                var original=config.autoDetect.get(main.get().target());
                if(original!=null && ready.contains(main.get().target()) && World.isChunkLoadedBlockPos(original.x(),original.z()) && CACHE.getEntityCache().getEntities().values().stream().noneMatch(e ->
                    e.getEntityType()==EntityType.ENDER_PEARL && !e.isRemoved() && (int)Math.floor(e.getX())==original.x() && (int)Math.floor(e.getZ())==original.z() &&
                    (int)Math.floor(e.getY())<=original.y() && (int)Math.floor(e.getY())>=original.y()-2))
                    MODULE.get(AutoLoadModule.class).whisper(owner.uuid(),alias,owner.name(),"Pearl saved in a new chamber at " + alias + ". Your original spot stays main.");
            }
        }
        return true;
    }
}
