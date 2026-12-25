package com.buddyapps.receipttracker;

import java.security.SecureRandom;

/** Monotonic ULID generator (48-bit timestamp + 80-bit randomness, Crockford base32). */
class Ids {
    private static final char[] ENCODING = "0123456789ABCDEFGHJKMNPQRSTVWXYZ".toCharArray();
    private static final int TIME_LEN = 10;
    private static final int RANDOM_LEN = 16;
    private static final SecureRandom RANDOM = new SecureRandom();
    private static long lastTime = -1;
    private static final byte[] lastRandom = new byte[10];

    static synchronized String ulid() {
        long time = Math.max(0, System.currentTimeMillis());
        if (time > lastTime) {
            lastTime = time;
            RANDOM.nextBytes(lastRandom);
        } else {
            // Same millisecond: increment the 80-bit random part to stay monotonic.
            for (int i = lastRandom.length - 1; i >= 0; i--) {
                lastRandom[i]++;
                if (lastRandom[i] != 0) break;
            }
        }
        char[] out = new char[TIME_LEN + RANDOM_LEN];
        long value = lastTime;
        for (int i = TIME_LEN - 1; i >= 0; i--) {
            out[i] = ENCODING[(int) (value % 32)];
            value /= 32;
        }
        // Encode 10 random bytes (80 bits) into 16 base32 chars, most significant first.
        for (int i = 0; i < RANDOM_LEN; i++) {
            int bitPos = i * 5;
            int byteIndex = bitPos / 8;
            int bitOffset = bitPos % 8;
            int v;
            if (bitOffset <= 3) {
                v = ((lastRandom[byteIndex] & 0xFF) >> (3 - bitOffset)) & 0x1F;
            } else {
                int hi = (lastRandom[byteIndex] & 0xFF) << (bitOffset - 3);
                int lo = (lastRandom[byteIndex + 1] & 0xFF) >> (11 - bitOffset);
                v = (hi | lo) & 0x1F;
            }
            out[TIME_LEN + i] = ENCODING[v];
        }
        return new String(out);
    }
}
