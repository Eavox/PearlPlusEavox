package dev.zenith.pearlplus;

import java.util.concurrent.ThreadLocalRandom;

/** Reserve the protocol budget for the command prefix and a fresh ten-character suffix. */
public final class MessageSuffix {
    public static final int LENGTH = 10;
    private static final String ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";
    private MessageSuffix() {}

    public static String append(String prefix, String body) {
        int budget = 256 - prefix.length() - 1 - LENGTH;
        if (budget < 0) throw new IllegalArgumentException("Whisper command prefix is too long");
        int end = Math.min(body.length(), budget);
        if (end > 0 && end < body.length() && Character.isHighSurrogate(body.charAt(end - 1))) end--;
        var result = new StringBuilder(prefix).append(body, 0, end).append(' ');
        var random = ThreadLocalRandom.current();
        for (int i = 0; i < LENGTH; i++) result.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        return result.toString();
    }
}
