package dev.zenith.pearlplus;

import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

/** One observed occupied-to-empty episode, measured with the monotonic clock. */
public final class EmptyPearlTimer {
    private boolean armed, counting;
    private long since;
    private int stage;
    private volatile Object episode;
    public void occupied() { armed=true; counting=false; stage=0; episode=null; }
    public void uncertain() { counting=false; episode=null; }
    public BooleanSupplier empty(long now) {
        if (!armed) return null;
        if (!counting) { counting=true; since=now; episode=new Object(); }
        if (stage>=2 || now-since < TimeUnit.MINUTES.toNanos(stage==0 ? 1 : 5)) return null;
        stage++;
        Object current=episode;
        if(stage==2) armed=false;
        return () -> episode==current;
    }
}
