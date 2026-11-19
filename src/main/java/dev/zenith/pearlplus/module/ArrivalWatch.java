package dev.zenith.pearlplus.module;

import com.zenith.cache.data.entity.EntityPlayer;
import com.zenith.util.config.Config.Client.Extra.PearlLoader.Pearl;
import java.util.UUID;
import static com.zenith.Globals.CACHE;

final class ArrivalWatch {
    record Point(double x, double y, double z) {
        boolean near(Pearl chamber) {
            double dx=x-chamber.x()-0.5, dz=z-chamber.z()-0.5;
            return dx*dx+dz*dz <= 2.5*2.5 && Math.abs(y-chamber.y()) <= 3;
        }
    }
    static Point locate(UUID player) {
        var entity = CACHE.getEntityCache().get(player);
        if (!(entity instanceof EntityPlayer) || entity.isRemoved()) return null;
        return new Point(entity.getX(), entity.getY(), entity.getZ());
    }
    final Pearl chamber;
    private Point previous;
    private long arrivedAt = Long.MIN_VALUE;
    ArrivalWatch(Pearl chamber, Point before) { this.chamber=chamber; previous=before; }
    boolean sample(Point current, long now) {
        if (chamber == null || current == null || !current.near(chamber)) arrivedAt=Long.MIN_VALUE;
        else if (previous == null || !previous.near(chamber) || jumped(previous,current)) arrivedAt=now;
        previous=current;
        return arrivedAt!=Long.MIN_VALUE && now-arrivedAt <= 3_000_000_000L;
    }
    private static boolean jumped(Point a, Point b) {
        double dx=a.x-b.x, dy=a.y-b.y, dz=a.z-b.z;
        return dx*dx+dy*dy+dz*dz >= 2.25;
    }
}
