package com.shiyue.reader;

public final class ReaderPagingTest {
    static void check(boolean value) { if (!value) throw new AssertionError(); }
    public static void main(String[] args) {
        check(ReaderPaging.target(0, 2500, 600, 1) == 600);
        check(ReaderPaging.target(2400, 2500, 600, 1) == 2500);
        check(ReaderPaging.target(2500, 2500, 600, 1) == 2500);
        check(ReaderPaging.target(600, 2500, 600, -1) == 0);
        check(ReaderPaging.target(0, 2500, 600, -1) == 0);
        check(ReaderPaging.target(0, 0, 600, 1) == 0);
        check(ReaderPaging.target(0, 50, 600, 1) == 50);
        for (int max : new int[]{1, 50, 600, 2501, 10000}) {
            int position = 0;
            int turns = 0;
            while (position < max) {
                int next = ReaderPaging.target(position, max, 600, 1);
                check(next > position && next - position <= 600 && next <= max);
                position = next;
                check(++turns <= max / 600 + 1);
            }
            while (position > 0) {
                int next = ReaderPaging.target(position, max, 600, -1);
                check(next < position && next >= 0);
                position = next;
            }
        }
        System.out.println("PASS: forward/backward paging, short chapters, boundary clamping, complete traversal");
    }
}
