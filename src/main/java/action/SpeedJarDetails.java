package action;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicInteger;

public class SpeedJarDetails {

    private static final ConcurrentMap<String, SpeedJarDetails> map = new ConcurrentHashMap<>();

    private volatile boolean active;
    private final AtomicInteger messages = new AtomicInteger();

    public static SpeedJarDetails getSpeedJarDetails(String channel) {
        // creates the entry only if it's missing, safely across threads
        return map.computeIfAbsent(channel, key -> new SpeedJarDetails());
    }

    private SpeedJarDetails() {
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public int getMessages() {
        return messages.get();
    }

    public void addMessage() {
        messages.incrementAndGet();
    }

    public void resetMessages() {
        messages.set(0);
    }
}