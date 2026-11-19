package dev.zenith.pearlplus.module;

import com.zenith.Proxy;
import com.zenith.feature.inventory.InventoryActionRequest;
import com.zenith.feature.inventory.actions.DropItem;
import com.zenith.feature.inventory.actions.InventoryAction;
import com.zenith.feature.inventory.util.InventoryUtil;
import com.zenith.mc.item.ItemRegistry;
import com.zenith.feature.player.World;
import com.zenith.feature.player.InputRequest;
import com.zenith.feature.player.RotationHelper;
import com.zenith.mc.block.BlockPos;
import com.zenith.util.config.Config.Client.Extra.PearlLoader.Pearl;
import com.zenith.util.RequestFuture;
import dev.zenith.pearlplus.RefillOffers;
import org.geysermc.mcprotocollib.protocol.codec.MinecraftPacket;
import org.geysermc.mcprotocollib.protocol.data.game.inventory.DropItemAction;
import org.geysermc.mcprotocollib.protocol.data.game.item.ItemStack;

import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

import static com.zenith.Globals.*;
import static dev.zenith.pearlplus.PearlPlusPlugin.PLUGIN_CONFIG;

/** Inventory actions are checked again at execution, never against a stale slot. */
final class PearlRefill {
    private final OutgoingChat chat;
    private final dev.zenith.pearlplus.InteractionScope scopes;
    PearlRefill(OutgoingChat chat, dev.zenith.pearlplus.InteractionScope scopes) { this.chat = chat; this.scopes = scopes; }
    void cancel(UUID player, String base) {
        offers.cancel(player, base);
        deliveries.removeIf(d -> {
            if (d.player().equals(player) && d.base().equalsIgnoreCase(base)) { d.valid().set(false); return true; }
            return false;
        });
    }
    private final RefillOffers offers = new RefillOffers();
    private final AtomicLong generation = new AtomicLong();
    private final ConcurrentLinkedQueue<Delivery> deliveries = new ConcurrentLinkedQueue<>();
    private record Delivery(RequestFuture future, AtomicBoolean packetCreated, AtomicBoolean valid, dev.zenith.pearlplus.DropReceipt receipt,
                            UUID player, String base, java.util.function.BooleanSupplier scoped, String name, Object session, long generation, long started) {}

    void clear() {
        generation.incrementAndGet();
        offers.clear();
        deliveries.forEach(d -> d.valid().set(false));
        deliveries.clear();
    }

    void afterPull(UUID player,String name,dev.zenith.pearlplus.PearlEntry pearl,Object session) {
        String base=pearl.alias();
        if(!live(session)) return;
        if(stock()==0) { ask(player,base,name,false); return; }
        var loader=CONFIG.client.extra.pearlLoader.pearls.stream().filter(p->p.id().equals(pearl.target())).findFirst();
        if(loader.isEmpty() || Proxy.getInstance().getCurrentPlayer().get()!=null) return;
        var pos=loader.get(); var scoped=scopes.token(player,base); long generationAtPull=generation.get();
        var recipient=ArrivalWatch.locate(player);
        if (recipient==null || !recipient.near(pos)) return;
        var stand=chooseSide(pos,recipient);
        if (stand==null) return;
        long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(12);
        java.util.function.BooleanSupplier available=() -> System.nanoTime()<deadline && scoped.getAsBoolean()
            && generation.get()==generationAtPull && live(session) && Proxy.getInstance().getCurrentPlayer().get()==null;
        Runnable aim=() -> {
            if (!available.getAsBoolean() || !at(stand)) return;
            var target=recipientAtChamber(player,pos);
            if (target==null) return;
            var rotation=RotationHelper.rotationTo(target.x(),target.y()+0.25,target.z());
            INPUTS.submit(InputRequest.builder().owner(this).priority(3000).yaw(rotation.getX()).pitch(rotation.getY()).build())
                .addInputExecutedListener(result -> {
                    if (result.getNow() && available.getAsBoolean())
                        drop(player,base,name,session,available,pos,stand,generationAtPull);
                });
        };
        if (at(stand)) aim.run();
        else BARITONE.pathTo(stand.x(),stand.y(),stand.z()).addExecutedListener(done -> aim.run());
    }

    private static boolean at(BlockPos spot) {
        var feet=CACHE.getPlayerCache().getThePlayer().blockPos();
        return feet.x()==spot.x() && feet.y()==spot.y() && feet.z()==spot.z();
    }

    private static ArrivalWatch.Point recipientAtChamber(UUID player,Pearl chamber) {
        var target=ArrivalWatch.locate(player);
        if (target==null || !target.near(chamber)) return null;
        var bot=CACHE.getPlayerCache().getThePlayer();
        double distance=Math.hypot(bot.getX()-target.x(),bot.getZ()-target.z());
        return distance>=1.5 && distance<=3.5 ? target : null;
    }

    private static BlockPos chooseSide(Pearl chamber,ArrivalWatch.Point recipient) {
        var bot=CACHE.getPlayerCache().getThePlayer();
        BlockPos best=null;
        double bestScore=Double.MAX_VALUE;
        for (int[] direction : new int[][] {{1,0},{-1,0},{0,1},{0,-1}}) {
            for (int offset : new int[]{2,3}) {
                int x=chamber.x()+direction[0]*offset, z=chamber.z()+direction[1]*offset;
                double range=Math.hypot(x+0.5-recipient.x(),z+0.5-recipient.z());
                if (range<1.5 || range>3.5 || !World.isChunkLoadedBlockPos(x,z)) continue;
                for (int y=(int)Math.floor(recipient.y())-1;y<=(int)Math.floor(recipient.y())+1;y++) {
                    if (!World.blocksMotion(World.getBlock(x,y-1,z)) || !clear(x,y,z) || !clear(x,y+1,z)) continue;
                    boolean lane=true;
                    for (int step=1;step<offset;step++) {
                        int sx=chamber.x()+direction[0]*step, sz=chamber.z()+direction[1]*step;
                        if (!clear(sx,y+1,sz) || !clear(sx,y,sz)) lane=false;
                    }
                    if (!lane) continue;
                    double score=Math.abs(range-2)+Math.abs(y-recipient.y())+0.05*Math.hypot(x+0.5-bot.getX(),z+0.5-bot.getZ());
                    if (score<bestScore) { bestScore=score; best=new BlockPos(x,y,z); }
                }
            }
        }
        return best;
    }
    private static boolean clear(int x,int y,int z) {
        String block=World.getBlock(x,y,z).name();
        return block.equals("air") || block.equals("cave_air") || block.equals("void_air");
    }
    private void drop(UUID player,String base,String name,Object session,java.util.function.BooleanSupplier scoped,
                      Pearl pos,BlockPos stand,long stamp) {
        var created = new AtomicBoolean();
        var valid = new AtomicBoolean(true);
        var receipt = new dev.zenith.pearlplus.DropReceipt();
        var action = new InventoryAction() {
            @Override public int containerId() { return 0; }
            @Override public MinecraftPacket packet() {
                if (!valid.get() || !scoped.getAsBoolean() || stamp != generation.get() || !live(session)
                    || Proxy.getInstance().getCurrentPlayer().get() != null
                    || !at(stand)) return null;
                var target=recipientAtChamber(player,pos);
                if (target==null) return null;
                var aim=RotationHelper.rotationTo(target.x(),target.y()+0.25,target.z());
                var bot=CACHE.getPlayerCache().getThePlayer();
                if (Math.abs(Math.IEEEremainder(bot.getYaw()-aim.getX(),360))>15
                    || Math.abs(bot.getPitch()-aim.getY())>15) return null;
                int slot = pearlSlot();
                if (slot < 0) return null;
                receipt.expect(slot, CACHE.getPlayerCache().getPlayerInventory().get(slot).getAmount());
                var packet = new DropItem(slot, DropItemAction.DROP_FROM_SELECTED).packet();
                created.set(packet != null);
                return packet;
            }
        };
        var future = INVENTORY.submit(InventoryActionRequest.builder().owner(this)
            .actions(action).priority(3000).build());
        deliveries.add(new Delivery(future, created, valid, receipt, player, base, scoped, name, session, stamp, System.nanoTime()));
    }

    void tick() {
        for (var delivery : deliveries) {
            boolean expired = System.nanoTime() - delivery.started() >= TimeUnit.SECONDS.toNanos(10);
            if (!delivery.future().isDone() && !expired) continue;
            if (!expired && delivery.future().getNow() && delivery.packetCreated().get()
                && !delivery.receipt().decreased() && System.nanoTime()-delivery.started() < TimeUnit.SECONDS.toNanos(3)) continue;
            delivery.valid().set(false);
            if (!deliveries.remove(delivery)) continue;
            if (!delivery.scoped().getAsBoolean() || delivery.generation() != generation.get() || !live(delivery.session())) continue;
            // Zenith also completes skipped inventory actions: require a real drop packet.
            // Automatic refill is silent. Never retry an uncertain item drop.

        }
    }

    void serverSlot(int container, int slot, ItemStack item, Object session) {
        if (container != 0) return;
        int count = isPearl(item) ? item.getAmount() : 0;
        for (var d:deliveries) if(d.session()==session && d.packetCreated().get()) d.receipt().update(slot,count);
    }

    int stock() {
        if (!Proxy.getInstance().isConnected() || Proxy.getInstance().isInQueue()) return -1;
        var items = CACHE.getPlayerCache().getPlayerInventory();
        int total = 0;
        for (int slot = 9; slot <= 45 && slot < items.size(); slot++) {
            var item = items.get(slot);
            if (isPearl(item)) total += item.getAmount();
        }
        return total;
    }

    private void ask(UUID player, String base, String name, boolean declined) {
        var config = PLUGIN_CONFIG.refill;
        if (!config.enabled || config.hasAsked(player)
            || !dev.zenith.pearlplus.PearlPlusConfig.RefillConfig.shouldAsk(stock(), declined)) return;
        long stamp = generation.get();
        Object session = Proxy.getInstance().getClient();
        var scoped = scopes.token(player, base);
        chat.enqueue(name, "Im low on pearl can you drop me some.", () -> {
            config.markAsked(player);
            saveConfigAsync();
        }, () -> scoped.getAsBoolean() && stamp == generation.get() && live(session) && !config.hasAsked(player)
            && dev.zenith.pearlplus.PearlPlusConfig.RefillConfig.shouldAsk(stock(), declined), 0);
    }

    private boolean live(Object session) {
        var proxy = Proxy.getInstance();
        return PLUGIN_CONFIG.autoLoad.enabled && PLUGIN_CONFIG.refill.enabled && proxy.isConnected() && !proxy.isInQueue()
            && proxy.getClient() == session;
    }
    private int pearlSlot() {
        return InventoryUtil.searchPlayerInventory(PearlRefill::isPearl);
    }
    private static boolean isPearl(ItemStack item) {
        if (item == null || item.getAmount() < 1) return false;
        return item.getId() == ItemRegistry.ENDER_PEARL.id();
    }
    private void whisper(UUID player, String base, String name, String message) {
        long stamp = generation.get();
        Object session = Proxy.getInstance().getClient();
        var scoped = scopes.token(player, base);
        chat.enqueue(name, message, () -> {}, () -> scoped.getAsBoolean() && stamp == generation.get() && live(session), 2);
    }
}
