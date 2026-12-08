package com.shiyue.reader;

/** Clamped viewport paging; an unchanged target means the chapter boundary was reached. */
final class ReaderPaging {
    static int target(int current, int maximum, int step, int direction) {
        int max = Math.max(0, maximum);
        int position = Math.max(0, Math.min(max, current));
        long target = (long) position + (direction > 0 ? 1 : -1) * (long) Math.max(1, step);
        return (int) Math.max(0L, Math.min((long) max, target));
    }
}
