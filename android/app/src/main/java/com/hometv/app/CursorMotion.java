package com.hometv.app;

/** Frame-driven cursor velocity in dp. No Android state or idle timer. */
final class CursorMotion {
    static final int LEFT = 1, RIGHT = 2, UP = 4, DOWN = 8;
    static final float MIN_SPEED = 180f, MAX_SPEED = 900f;
    private int held;
    private long startedAt, lastInputAt, lastFrameNs = -1;
    private float deltaX, deltaY;

    int horizontal() { return ((held & RIGHT) != 0 ? 1 : 0) - ((held & LEFT) != 0 ? 1 : 0); }
    int vertical() { return ((held & DOWN) != 0 ? 1 : 0) - ((held & UP) != 0 ? 1 : 0); }
    boolean isHeld(int direction) { return (held & direction) != 0; }
    boolean isMoving() { return horizontal() != 0 || vertical() != 0; }
    float deltaX() { return deltaX; }
    float deltaY() { return deltaY; }

    boolean keyDown(int direction, boolean repeat, long now) {
        // Repeats after cancellation cannot restart a released/consumed key.
        if (repeat && (held & direction) == 0) return false;
        boolean fresh = (held & direction) == 0;
        if (fresh) {
            if (held == 0) lastFrameNs = -1;
            held |= direction;
            startedAt = now;
        }
        lastInputAt = now;
        return fresh;
    }

    void keyUp(int direction, long now) {
        if ((held & direction) == 0) return;
        held &= ~direction;
        startedAt = now;
        if (held == 0) stop();
    }

    void expire(long nowMs, long inputTimeoutMs) {
        if (held != 0 && nowMs - lastInputAt > inputTimeoutMs) stop();
    }

    boolean advance(long nowNs, long nowMs, long inputTimeoutMs) {
        deltaX = deltaY = 0;
        // Protect against a missing key-up, in addition to explicit lifecycle cancellation.
        expire(nowMs, inputTimeoutMs);
        if (!isMoving()) return false;
        if (lastFrameNs < 0) { lastFrameNs = nowNs; return true; }
        float seconds = Math.max(0f, Math.min(.032f, (nowNs - lastFrameNs) / 1_000_000_000f));
        lastFrameNs = nowNs;
        float acceleration = Math.min(1f, Math.max(0f, (nowMs - startedAt) / 700f));
        float distance = (MIN_SPEED + (MAX_SPEED - MIN_SPEED) * acceleration) * seconds;
        int dx = horizontal(), dy = vertical();
        if (dx != 0 && dy != 0) distance *= .70710678f;
        deltaX = dx * distance;
        deltaY = dy * distance;
        return true;
    }

    void stop() {
        held = 0;
        lastFrameNs = -1;
        deltaX = deltaY = 0;
    }
}
