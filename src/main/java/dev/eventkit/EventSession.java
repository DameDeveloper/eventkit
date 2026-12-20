package dev.eventkit;

import java.util.*;

/** Bukkit 없이 테스트할 수 있는 이벤트 상태: 남은 시간과 점수. */
public final class EventSession {
    public record Entry(String player, int points) {}

    private final int totalSeconds;
    private int remaining;
    private final Map<String, Integer> points = new HashMap<>();

    public EventSession(int seconds) {
        if (seconds <= 0) throw new IllegalArgumentException("seconds must be > 0");
        this.totalSeconds = seconds;
        this.remaining = seconds;
    }

    /** 1초 진행. 끝났으면 true. */
    public boolean tick() {
        if (remaining > 0) remaining--;
        return remaining == 0;
    }

    public void add(String player, int amount) {
        points.merge(player, amount, Integer::sum);
    }

    public int points(String player) { return points.getOrDefault(player, 0); }
    public int remaining() { return remaining; }
    public double progress() { return (double) remaining / totalSeconds; }

    /** 점수 내림차순, 같으면 이름순. 0점 이하는 순위에서 뺀다. */
    public List<Entry> top(int n) {
        return points.entrySet().stream()
                .filter(e -> e.getValue() > 0)
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed()
                        .thenComparing(Map.Entry.comparingByKey()))
                .limit(n)
                .map(e -> new Entry(e.getKey(), e.getValue()))
                .toList();
    }

    /** "1m 30s", "45s" 같은 형식을 초로. 숫자만 있으면 초. 잘못되면 -1. */
    public static int parseDuration(String s) {
        if (s == null || !s.matches("(\\d+h)?(\\d+m)?(\\d+s?)?") || s.isEmpty()) return -1;
        int total = 0, num = 0;
        for (char c : s.toCharArray()) {
            if (Character.isDigit(c)) { num = num * 10 + (c - '0'); if (num > 86400) return -1; continue; }
            total += switch (c) { case 'h' -> num * 3600; case 'm' -> num * 60; default -> num; };
            num = 0;
        }
        total += num;
        return total > 0 && total <= 86400 ? total : -1;
    }

    public static String format(int seconds) {
        int h = seconds / 3600, m = seconds % 3600 / 60, s = seconds % 60;
        return h > 0 ? String.format("%d:%02d:%02d", h, m, s) : String.format("%d:%02d", m, s);
    }
}
