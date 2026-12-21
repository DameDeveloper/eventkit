package dev.eventkit;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;

import java.util.List;

@SuppressWarnings("deprecation") // 레거시 색 코드(&)와 문자열 제목: 1.20~1.21 Paper·Spigot 공통으로 쓰려고
public final class EventKitPlugin extends JavaPlugin implements Listener, TabCompleter {
    private EventSession session;
    private BukkitTask task;
    private BossBar bar;
    private Scoreboard board;

    @Override public void onEnable() {
        saveDefaultConfig();
        if (!new java.io.File(getDataFolder(), "config_en.yml").exists()) saveResource("config_en.yml", false);
        getServer().getPluginManager().registerEvents(this, this);
        getCommand("eventkit").setTabCompleter(this);
    }

    @Override public void onDisable() { finish(); }

    private String msg(String key) {
        return color(getConfig().getString("messages." + key, key));
    }
    private static String color(String s) { return ChatColor.translateAlternateColorCodes('&', s); }
    private void broadcast(String text) { Bukkit.broadcastMessage(msg("prefix") + text); }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        String sub = args.length > 0 ? args[0].toLowerCase() : "";
        switch (sub) {
            case "start" -> {
                if (session != null) { sender.sendMessage(msg("prefix") + msg("already-running")); return true; }
                int secs = args.length > 1 ? EventSession.parseDuration(args[1]) : 300;
                if (secs < 0) { sender.sendMessage(msg("prefix") + "시간 형식: 90, 5m, 1m30s"); return true; }
                start(secs);
            }
            case "stop" -> {
                if (session == null) { sender.sendMessage(msg("prefix") + msg("not-running")); return true; }
                finish();
                broadcast(msg("stopped"));
            }
            case "add" -> {
                if (session == null) { sender.sendMessage(msg("prefix") + msg("not-running")); return true; }
                if (args.length < 3) { sender.sendMessage("/" + label + " add <플레이어> <점수>"); return true; }
                int n;
                try { n = Integer.parseInt(args[2]); } catch (NumberFormatException e) { sender.sendMessage("점수는 숫자로"); return true; }
                session.add(args[1], n);
                refreshSidebar();
                sender.sendMessage(msg("prefix") + args[1] + ": " + session.points(args[1]) + "점");
            }
            case "top" -> {
                if (session == null) { sender.sendMessage(msg("prefix") + msg("not-running")); return true; }
                announce(sender::sendMessage);
            }
            case "reload" -> { reloadConfig(); sender.sendMessage(msg("prefix") + "설정을 다시 읽었습니다."); }
            default -> sender.sendMessage("/" + label + " <start [시간]|stop|add <플레이어> <점수>|top|reload>");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String l, String[] args) {
        if (args.length == 1) return List.of("start", "stop", "add", "top", "reload").stream()
                .filter(x -> x.startsWith(args[0].toLowerCase())).toList();
        if (args.length == 2 && args[0].equalsIgnoreCase("start")) return List.of("1m", "5m", "10m");
        return null; // 기본: 플레이어 이름
    }

    private void start(int secs) {
        session = new EventSession(secs);
        bar = Bukkit.createBossBar(bossTitle(), BarColor.YELLOW, BarStyle.SOLID);
        Bukkit.getOnlinePlayers().forEach(bar::addPlayer);
        board = Bukkit.getScoreboardManager().getNewScoreboard();
        Objective o = board.registerNewObjective("eventkit", "dummy", msg("sidebar-title"));
        o.setDisplaySlot(DisplaySlot.SIDEBAR);
        Bukkit.getOnlinePlayers().forEach(p -> p.setScoreboard(board));
        broadcast(msg("started").replace("{time}", EventSession.format(secs)));
        task = Bukkit.getScheduler().runTaskTimer(this, () -> {
            boolean done = session.tick();
            bar.setTitle(bossTitle());
            bar.setProgress(Math.max(0, Math.min(1, session.progress())));
            if (done) {
                broadcast(msg("ended"));
                announce(Bukkit::broadcastMessage);
                giveRewards();
                finish();
            }
        }, 20L, 20L);
    }

    private String bossTitle() {
        return msg("bossbar").replace("{time}", EventSession.format(session.remaining()));
    }

    private void announce(java.util.function.Consumer<String> out) {
        var top = session.top(Math.max(3, getConfig().getInt("sidebar-size", 5)));
        if (top.isEmpty()) { out.accept(msg("prefix") + msg("no-players")); return; }
        for (int i = 0; i < top.size(); i++) {
            out.accept(msg("rank-line").replace("{rank}", String.valueOf(i + 1))
                    .replace("{player}", top.get(i).player())
                    .replace("{points}", String.valueOf(top.get(i).points())));
        }
    }

    private void giveRewards() {
        var top = session.top(Integer.MAX_VALUE);
        var rewards = getConfig().getConfigurationSection("rewards");
        if (rewards == null) return;
        for (int i = 0; i < top.size(); i++) {
            // 닉네임은 영문·숫자·_ 만 허용해 명령어 끼워넣기를 막는다 (add 명령으로 임의 이름이 들어올 수 있음)
            String name = top.get(i).player();
            if (!name.matches("\\w{1,16}")) continue;
            for (String c : rewards.getStringList(String.valueOf(i + 1))) {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), c.replace("{player}", name));
            }
        }
    }

    private void refreshSidebar() {
        if (board == null) return;
        Objective o = board.getObjective("eventkit");
        board.getEntries().forEach(board::resetScores);
        for (var e : session.top(getConfig().getInt("sidebar-size", 5))) o.getScore(e.player()).setScore(e.points());
    }

    private void finish() {
        if (task != null) task.cancel();
        if (bar != null) bar.removeAll();
        if (board != null) {
            var main = Bukkit.getScoreboardManager().getMainScoreboard();
            Bukkit.getOnlinePlayers().forEach(p -> { if (p.getScoreboard() == board) p.setScoreboard(main); });
        }
        task = null; bar = null; board = null; session = null;
    }

    @EventHandler public void onDeath(PlayerDeathEvent e) {
        Player killer = e.getEntity().getKiller();
        if (session == null || killer == null || killer.equals(e.getEntity())) return;
        session.add(killer.getName(), getConfig().getInt("points-per-kill", 1));
        refreshSidebar();
    }

    @EventHandler public void onJoin(PlayerJoinEvent e) {
        if (session == null) return;
        bar.addPlayer(e.getPlayer());
        e.getPlayer().setScoreboard(board);
    }
}
