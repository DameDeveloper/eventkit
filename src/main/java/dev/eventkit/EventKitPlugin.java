package dev.eventkit;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Firework;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.TextComponent;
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

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@SuppressWarnings("deprecation") // 레거시 색 코드(&)와 문자열 제목: 1.20~1.21 Paper·Spigot 공통으로 쓰려고
public final class EventKitPlugin extends JavaPlugin implements Listener, TabCompleter {
    private EventSession session;
    private BukkitTask task;
    private BossBar bar;
    private Scoreboard board;
    private BukkitTask countdown;
    private String leader;
    private final Set<UUID> ourFireworks = new HashSet<>();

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
                if (session != null || countdown != null) { sender.sendMessage(msg("prefix") + msg("already-running")); return true; }
                int secs = args.length > 1 ? EventSession.parseDuration(args[1]) : 300;
                if (secs < 0) { sender.sendMessage(msg("prefix") + "시간 형식: 90, 5m, 1m30s"); return true; }
                if (fx()) startCountdown(secs); else start(secs);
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
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target != null && fx()) gain(target, n);
                checkLeader();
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
            double prog = Math.max(0, Math.min(1, session.progress()));
            bar.setProgress(prog);
            bar.setColor(prog > 0.5 ? BarColor.GREEN : prog > 0.2 ? BarColor.YELLOW : BarColor.RED);
            int left = session.remaining();
            if (fx() && !done && left <= 10) {
                Bukkit.getOnlinePlayers().forEach(p -> {
                    p.sendTitle("", msg("last-seconds").replace("{time}", String.valueOf(left)), 0, 22, 0);
                    sound(p, "block.note_block.hat", 1f, left <= 3 ? 2f : 1.4f);
                });
            }
            if (done) {
                broadcast(msg("ended"));
                announce(Bukkit::broadcastMessage);
                if (fx()) celebrate();
                giveRewards();
                finish();
            }
        }, 20L, 20L);
    }

    private boolean fx() { return getConfig().getBoolean("effects", true); }

    private void sound(Player p, String key, float vol, float pitch) { p.playSound(p.getLocation(), "minecraft:" + key, vol, pitch); }

    // 서버 버전마다 파티클 이름이 달라서 (1.20.4 이하 VILLAGER_HAPPY, 1.20.5 이상 HAPPY_VILLAGER) 이름으로 찾는다
    private static void particle(Location at, int count, String... names) {
        for (String n : names) {
            try { at.getWorld().spawnParticle(Particle.valueOf(n), at, count, 0.4, 0.6, 0.4, 0.05); return; }
            catch (IllegalArgumentException ignored) { }
        }
    }

    private void actionBar(Player p, String text) {
        p.spigot().sendMessage(ChatMessageType.ACTION_BAR, TextComponent.fromLegacyText(text));
    }

    private void gain(Player p, int n) {
        actionBar(p, msg(n >= 0 ? "gain" : "loss").replace("{points}", String.valueOf(Math.abs(n)))
                .replace("{total}", String.valueOf(session.points(p.getName()))));
        sound(p, n >= 0 ? "entity.experience_orb.pickup" : "entity.villager.no", 1f, 1.2f);
        if (n > 0) particle(p.getLocation().add(0, 1, 0), 20, "HAPPY_VILLAGER", "VILLAGER_HAPPY");
    }

    private void checkLeader() {
        var top = session.top(1);
        if (top.isEmpty() || top.get(0).player().equals(leader)) return;
        leader = top.get(0).player();
        if (!fx()) return;
        broadcast(msg("new-leader").replace("{player}", leader).replace("{points}", String.valueOf(top.get(0).points())));
        Bukkit.getOnlinePlayers().forEach(p -> sound(p, "block.note_block.chime", 1f, 1.5f));
    }

    private void startCountdown(int secs) {
        int[] n = {3};
        countdown = Bukkit.getScheduler().runTaskTimer(this, () -> {
            if (n[0] > 0) {
                Bukkit.getOnlinePlayers().forEach(p -> {
                    p.sendTitle(color("&e&l" + n[0]), msg("countdown-sub"), 0, 25, 5);
                    sound(p, "block.note_block.pling", 1f, 1f);
                });
                n[0]--;
                return;
            }
            countdown.cancel(); countdown = null;
            Bukkit.getOnlinePlayers().forEach(p -> {
                p.sendTitle(msg("go-title"), msg("go-sub").replace("{time}", EventSession.format(secs)), 0, 30, 10);
                sound(p, "entity.ender_dragon.growl", 0.6f, 1.4f);
            });
            start(secs);
        }, 0L, 20L);
    }

    private void celebrate() {
        var top = session.top(3);
        String sub = top.isEmpty() ? msg("no-players")
                : msg("winner-sub").replace("{player}", top.get(0).player()).replace("{points}", String.valueOf(top.get(0).points()));
        Bukkit.getOnlinePlayers().forEach(p -> {
            p.sendTitle(msg("end-title"), sub, 5, 70, 20);
            sound(p, "ui.toast.challenge_complete", 1f, 1f);
        });
        Color[] colors = {Color.fromRGB(0xFFD700), Color.fromRGB(0xC0C0C0), Color.fromRGB(0xCD7F32)};
        for (int i = 0; i < top.size(); i++) {
            Player p = Bukkit.getPlayerExact(top.get(i).player());
            if (p == null) continue;
            if (i == 0) p.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, 200, 0));
            for (int k = 0; k < 3 - i; k++) {
                Color c = colors[i];
                Bukkit.getScheduler().runTaskLater(this, () -> {
                    if (!p.isOnline()) return;
                    Firework fw = p.getWorld().spawn(p.getLocation().add(0, 1, 0), Firework.class);
                    ourFireworks.add(fw.getUniqueId());
                    var meta = fw.getFireworkMeta();
                    meta.addEffect(FireworkEffect.builder().with(FireworkEffect.Type.BALL_LARGE)
                            .withColor(c).withFade(Color.WHITE).trail(true).flicker(true).build());
                    meta.setPower(0); // 낮게 터져서 화면에 잘 보이게
                    fw.setFireworkMeta(meta);
                    Bukkit.getScheduler().runTaskLater(this, () -> ourFireworks.remove(fw.getUniqueId()), 100L);
                }, 10L * k);
            }
        }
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
        if (countdown != null) countdown.cancel();
        task = null; bar = null; board = null; session = null; countdown = null; leader = null;
    }

    @EventHandler public void onDeath(PlayerDeathEvent e) {
        Player killer = e.getEntity().getKiller();
        if (session == null || killer == null || killer.equals(e.getEntity())) return;
        int pts = getConfig().getInt("points-per-kill", 1);
        session.add(killer.getName(), pts);
        refreshSidebar();
        if (fx()) {
            gain(killer, pts);
            particle(e.getEntity().getLocation().add(0, 1, 0), 30, "POOF", "EXPLOSION_NORMAL");
        }
        checkLeader();
    }

    @EventHandler public void onJoin(PlayerJoinEvent e) {
        if (session == null) return;
        bar.addPlayer(e.getPlayer());
        e.getPlayer().setScoreboard(board);
    }

    // 우리가 쏜 축하 폭죽은 플레이어에게 피해를 주지 않는다
    @EventHandler public void onFireworkDamage(EntityDamageByEntityEvent e) {
        if (e.getDamager() instanceof Firework && ourFireworks.contains(e.getDamager().getUniqueId())) e.setCancelled(true);
    }
}
