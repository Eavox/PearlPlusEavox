package dev.zenith.pearlplus;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class EmptyPearlTimerTest {
    private static final long MIN=60_000_000_000L;
    @Test void knownPlayerGetsExactlyTwoReminders() {
        var timer=new EmptyPearlTimer(); assertNull(timer.empty(0)); assertNull(timer.empty(6*MIN));
        timer.occupied(); assertNull(timer.empty(10*MIN)); assertNull(timer.empty(11*MIN-1));
        assertNotNull(timer.empty(11*MIN)); assertNull(timer.empty(15*MIN-1)); assertNotNull(timer.empty(15*MIN)); assertNull(timer.empty(25*MIN));
    }
    @Test void replacementInvalidatesQueuedWhisperAndRearmsNextEpisode() {
        var timer=new EmptyPearlTimer();timer.occupied();timer.empty(0);var queued=timer.empty(MIN);
        timer.occupied(); assertFalse(queued.getAsBoolean());assertNull(timer.empty(5*MIN));assertNotNull(timer.empty(6*MIN));
    }
    @Test void uncertaintyCannotRepeatFirstReminder() {
        var timer=new EmptyPearlTimer();timer.occupied();timer.empty(0);var first=timer.empty(MIN);
        timer.uncertain();assertFalse(first.getAsBoolean());assertNull(timer.empty(2*MIN));assertNull(timer.empty(3*MIN));assertNotNull(timer.empty(7*MIN));
    }
}
