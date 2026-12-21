package com.jatikcases;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.ChatFormatting;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

public class JatikCases implements ModInitializer {
    public static final String MOD_ID = "jatikcases";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final List<Prize> DONATE = List.of(
            new Prize("ᴊᴜѕᴛ", "just", "red_concrete", 34, 1),
            new Prize("ᴅᴇʟᴜxᴇ", "deluxe", "pink_concrete", 27, 2),
            new Prize("ʀᴀɪᴅᴇʀ", "raider", "red_concrete", 20, 3),
            new Prize("ᴋʟᴏѕᴛʀɪʏ", "klostriy", "purple_concrete", 13, 4),
            new Prize("ᴊᴀᴛɪᴋ", "jatik", "lime_concrete", 6, 5)
    );
    private static final List<Prize> MONEY = List.of(
            new Prize("1 000 000", "1000000", "yellow_concrete", 30, 0),
            new Prize("2 000 000", "2000000", "yellow_concrete", 22, 0),
            new Prize("5 000 000", "5000000", "orange_concrete", 17, 0),
            new Prize("10 000 000", "10000000", "orange_concrete", 12, 0),
            new Prize("20 000 000", "20000000", "gold_block", 8, 0),
            new Prize("35 000 000", "35000000", "gold_block", 5, 0),
            new Prize("50 000 000", "50000000", "gold_block", 3, 0),
            new Prize("75 000 000", "75000000", "emerald_block", 2, 0),
            new Prize("100 000 000", "100000000", "diamond_block", 1, 0)
    );

    private final Map<UUID, Counts> counts = new HashMap<>();
    private final Map<UUID, Integer> bestRanks = new HashMap<>();
    private final Map<UUID, Spin> spins = new HashMap<>();
    private Path dataFile;
    private Path configFile;
    private int durationTicks = 120;
    private double radius = 1.65;

    @Override public void onInitialize() {
        dataFile = FabricLoader.getInstance().getConfigDir().resolve("jatikcases-data.json");
        configFile = FabricLoader.getInstance().getConfigDir().resolve("jatikcases.json");
        loadConfig(); loadData();
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> dispatcher.register(
                Commands.literal("csgo")
                        .executes(ctx -> openChooser(ctx.getSource().getPlayerOrException()))
                        .then(Commands.literal("donate").executes(ctx -> start(ctx.getSource().getPlayerOrException(), CaseType.DONATE)))
                        .then(Commands.literal("money").executes(ctx -> start(ctx.getSource().getPlayerOrException(), CaseType.MONEY)))
                        .then(Commands.literal("grant")
                                .then(Commands.argument("player", StringArgumentType.word())
                                        .then(Commands.argument("amount", IntegerArgumentType.integer(1, 10000))
                                                .executes(ctx -> grant(ctx.getSource(), StringArgumentType.getString(ctx, "player"), IntegerArgumentType.getInteger(ctx, "amount"))))))
                        .then(Commands.literal("reload").requires(s -> s.hasPermission(4)).executes(ctx -> { loadConfig(); ctx.getSource().sendSuccess(() -> Component.literal("JatikCases config reloaded."), true); return 1; }))
        ));
        ServerTickEvents.END_SERVER_TICK.register(this::tick);
        LOGGER.info("JatikCases initialized. Use /csgo");
    }

    private int openChooser(ServerPlayer player) {
        player.sendSystemMessage(Component.literal("✦ JATIK CASES ✦").withStyle(ChatFormatting.GOLD));
        player.sendSystemMessage(Component.literal("Донатный кейс: ").withStyle(ChatFormatting.GRAY).append(Component.literal("/csgo donate").withStyle(ChatFormatting.GREEN)));
        player.sendSystemMessage(Component.literal("Денежный кейс: ").withStyle(ChatFormatting.GRAY).append(Component.literal("/csgo money").withStyle(ChatFormatting.YELLOW)));
        Counts c = counts.computeIfAbsent(player.getUUID(), k -> new Counts());
        player.sendSystemMessage(Component.literal("У тебя кейсов — донат: " + c.donate + ", деньги: " + c.money).withStyle(ChatFormatting.AQUA));
        return 1;
    }

    private int grant(net.minecraft.commands.CommandSourceStack source, String name, int amount) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        if (source.getEntity() != null || !source.hasPermission(4)) { source.sendFailure(Component.literal("Эту команду может выполнять только консоль сервера.")); return 0; }
        ServerPlayer target = source.getServer().getPlayerList().getPlayerByName(name);
        if (target == null) { source.sendFailure(Component.literal("Игрок должен быть онлайн: " + name)); return 0; }
        Counts c = counts.computeIfAbsent(target.getUUID(), k -> new Counts());
        c.donate = Math.addExact(c.donate, amount); c.money = Math.addExact(c.money, amount); saveData();
        source.sendSuccess(() -> Component.literal("Выдано игроку " + name + ": " + amount + " донатных и " + amount + " денежных кейсов."), true);
        target.sendSystemMessage(Component.literal("Тебе выдали " + amount + " донатных и " + amount + " денежных кейсов! Используй /csgo.").withStyle(ChatFormatting.GREEN));
        return 1;
    }

    private int start(ServerPlayer player, CaseType type) {
        if (spins.containsKey(player.getUUID())) { player.sendSystemMessage(Component.literal("Рулетка уже крутится!")); return 0; }
        Counts c = counts.computeIfAbsent(player.getUUID(), k -> new Counts());
        if (type == CaseType.DONATE && c.donate <= 0 || type == CaseType.MONEY && c.money <= 0) {
            player.sendSystemMessage(Component.literal("У тебя нет такого кейса. Попроси администратора выдать его." ).withStyle(ChatFormatting.RED)); return 0;
        }
        if (type == CaseType.DONATE) c.donate--; else c.money--;
        saveData();
        List<Prize> pool = type == CaseType.DONATE ? DONATE : MONEY;
        Prize winning = weighted(pool);
        List<Prize> track = new ArrayList<>();
        for (int i = 0; i < 12; i++) track.add(pool.get(i % pool.size()));
        int winnerIndex = 9;
        track.set(winnerIndex, winning);
        String tag = "jc_" + player.getUUID().toString().replace("-", "").substring(0, 12);
        Spin spin = new Spin(player, type, track, winnerIndex, tag, winning, durationTicks);
        spins.put(player.getUUID(), spin);
        spawnTrack(player, spin);
        player.sendSystemMessage(Component.literal(type == CaseType.DONATE ? "✦ DONATE CASE ✦" : "✦ MONEY CASE ✦").withStyle(ChatFormatting.GOLD));
        return 1;
    }

    private Prize weighted(List<Prize> pool) {
        int total = pool.stream().mapToInt(p -> p.weight).sum(); int roll = new Random().nextInt(total);
        for (Prize p : pool) { roll -= p.weight; if (roll < 0) return p; } return pool.get(0);
    }

    private void spawnTrack(ServerPlayer player, Spin s) {
        Vec3 center = player.position().add(0, 2.0, 0);
        for (int i = 0; i < s.track.size(); i++) {
            Prize p = s.track.get(i); double a = Math.PI * 2 * i / s.track.size();
            double x = center.x + Math.cos(a) * radius, z = center.z + Math.sin(a) * radius;
            String base = "execute in " + player.level().dimension().location() + " run summon minecraft:block_display " + x + " " + center.y + " " + z + " {Tags:[\"" + s.tag + "\",\"" + s.tag + "_b" + i + "\"],block_state:{Name:\"minecraft:" + p.block + "\"},transformation:{scale:[0.35f,0.35f,0.35f]}}";
            run(player.getServer(), base);
            String json = "{\"text\":\"" + p.label + "\",\"color\":\"white\",\"bold\":true}";
            run(player.getServer(), "execute in " + player.level().dimension().location() + " run summon minecraft:text_display " + x + " " + (center.y + .42) + " " + z + " {Tags:[\"" + s.tag + "\",\"" + s.tag + "_t" + i + "\"],text:'" + json + "',billboard:\"center\",shadow:1b,background:0}");
        }
    }

    private void tick(MinecraftServer server) {
        Iterator<Spin> it = spins.values().iterator();
        while (it.hasNext()) {
            Spin s = it.next(); ServerPlayer p = server.getPlayerList().getPlayer(s.player.getUUID());
            if (p == null) { removeEntities(server, s); it.remove(); continue; }
            s.tick++;
            double progress = Math.min(1.0, (double)s.tick / s.duration);
            double eased = 1.0 - Math.pow(1.0 - progress, 3.2);
            double angleOffset = eased * Math.PI * 2 * 8;
            if (s.tick % 4 == 0) {
                Vec3 center = p.position().add(0, 2.0, 0);
                for (int i = 0; i < s.track.size(); i++) {
                    double a = Math.PI * 2 * i / s.track.size() + angleOffset;
                    double x = center.x + Math.cos(a) * radius, z = center.z + Math.sin(a) * radius;
                    String dimension = p.level().dimension().location().toString();
                    run(server, "execute in " + dimension + " run tp @e[tag=" + s.tag + "_b" + i + ",limit=1] " + x + " " + center.y + " " + z);
                    run(server, "execute in " + dimension + " run tp @e[tag=" + s.tag + "_t" + i + ",limit=1] " + x + " " + (center.y + .42) + " " + z);
                }
            }
            if (s.tick >= s.duration) {
                removeEntities(server, s); award(server, p, s); it.remove();
            }
        }
    }

    private void award(MinecraftServer server, ServerPlayer player, Spin s) {
        Prize prize = s.winner;
        if (s.type == CaseType.MONEY) {
            long amount = Long.parseLong(prize.value);
            try {
                Class<?> apiClass = Class.forName("com.reazip.economycraft.api.v1.EconomyCraftApi");
                Object api = apiClass.getMethod("get", MinecraftServer.class).invoke(null, server);
                Object balances = apiClass.getMethod("balances").invoke(api);
                Class<?> balanceApi = Class.forName("com.reazip.economycraft.api.v1.BalanceApi");
                Method addMoney = balanceApi.getMethod("addMoney", UUID.class, long.class);
                Object result = addMoney.invoke(balances, player.getUUID(), amount);
                Class<?> mutationResult = Class.forName("com.reazip.economycraft.api.v1.BalanceMutationResult");
                boolean ok = (boolean) mutationResult.getMethod("successful").invoke(result);
                if (ok) player.sendSystemMessage(Component.literal("✦ ВЫИГРЫШ: " + prize.label + "$ зачислено на баланс! ✦").withStyle(ChatFormatting.GOLD));
                else player.sendSystemMessage(Component.literal("Не удалось начислить деньги EconomyCraft. Сообщи администрации." ).withStyle(ChatFormatting.RED));
            } catch (Exception e) { LOGGER.error("EconomyCraft API error", e); player.sendSystemMessage(Component.literal("EconomyCraft не найден или API недоступно. Награда не начислена — обратись к администрации." ).withStyle(ChatFormatting.RED)); }
        } else {
            int previous = Math.max(bestRanks.getOrDefault(player.getUUID(), 0), readLuckPermsRank(player));
            if (prize.rank > previous) {
                String command = "lp user " + player.getGameProfile().getName() + " parent set " + prize.value;
                run(server, command); bestRanks.put(player.getUUID(), prize.rank); saveData();
                player.sendSystemMessage(Component.literal("✦ ТЕБЕ ВЫПАЛ DONATE: " + prize.label + "! Привилегия выдана! ✦").withStyle(ChatFormatting.LIGHT_PURPLE));
            } else player.sendSystemMessage(Component.literal("✦ ТЕБЕ ВЫПАЛ DONATE: " + prize.label + ", но у тебя уже есть такая или выше! ✦").withStyle(ChatFormatting.YELLOW));
        }
    }

    private int readLuckPermsRank(ServerPlayer player) {
        try {
            Class<?> provider = Class.forName("net.luckperms.api.LuckPermsProvider");
            Object luckPerms = provider.getMethod("get").invoke(null);
            Class<?> luckPermsApi = Class.forName("net.luckperms.api.LuckPerms");
            Object userManager = luckPermsApi.getMethod("getUserManager").invoke(luckPerms);
            Class<?> userManagerApi = Class.forName("net.luckperms.api.model.user.UserManager");
            Object user = userManagerApi.getMethod("getUser", UUID.class).invoke(userManager, player.getUUID());
            if (user == null) {
                Object future = userManagerApi.getMethod("loadUser", UUID.class).invoke(userManager, player.getUUID());
                user = ((java.util.concurrent.CompletableFuture<?>) future).join();
            }
            String primary = (String) Class.forName("net.luckperms.api.model.user.User").getMethod("getPrimaryGroup").invoke(user);
            return switch (primary.toLowerCase(Locale.ROOT)) {
                case "just" -> 1; case "deluxe" -> 2; case "raider" -> 3; case "klostriy" -> 4; case "jatik" -> 5; default -> 0;
            };
        } catch (ClassNotFoundException e) {
            LOGGER.warn("LuckPerms API not found; using JatikCases saved rank state.");
        } catch (Exception e) {
            LOGGER.warn("Could not read LuckPerms primary group for {}", player.getGameProfile().getName(), e);
        }
        return 0;
    }

    private void removeEntities(MinecraftServer server, Spin s) { run(server, "kill @e[tag=" + s.tag + "]"); }
    private void run(MinecraftServer server, String command) { try { server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command); } catch (Exception e) { LOGGER.warn("Could not run command: {}", command, e); } }

    private void loadConfig() {
        try {
            if (Files.notExists(configFile)) {
                Files.createDirectories(configFile.getParent());
                Files.writeString(configFile, "{\n  \"durationTicks\": 120,\n  \"radius\": 1.65,\n  \"donateWeights\": {\"just\": 34, \"deluxe\": 27, \"raider\": 20, \"klostriy\": 13, \"jatik\": 6},\n  \"moneyWeights\": {\"1000000\": 30, \"2000000\": 22, \"5000000\": 17, \"10000000\": 12, \"20000000\": 8, \"35000000\": 5, \"50000000\": 3, \"75000000\": 2, \"100000000\": 1}\n}\n");
            }
            Map<?, ?> cfg = GSON.fromJson(Files.readString(configFile), Map.class);
            if (cfg != null) {
                if (cfg.get("durationTicks") instanceof Number n) durationTicks = Math.max(40, Math.min(400, n.intValue()));
                if (cfg.get("radius") instanceof Number n) radius = Math.max(.8, Math.min(4.0, n.doubleValue()));
                applyWeights(DONATE, cfg.get("donateWeights")); applyWeights(MONEY, cfg.get("moneyWeights"));
            }
        } catch (Exception e) { LOGGER.error("Cannot load config", e); }
    }
    private void applyWeights(List<Prize> prizes, Object raw) {
        if (!(raw instanceof Map<?, ?> weights)) return;
        for (Prize prize : prizes) {
            Object value = weights.get(prize.value);
            if (value instanceof Number n) prize.weight = Math.max(1, Math.min(100000, n.intValue()));
        }
    }

    private void loadData() {
        try { if (Files.exists(dataFile)) { SaveData d = GSON.fromJson(Files.readString(dataFile), SaveData.class); if (d != null) { if (d.counts != null) counts.putAll(d.counts); if (d.bestRanks != null) bestRanks.putAll(d.bestRanks); } } }
        catch (Exception e) { LOGGER.error("Cannot load saved cases", e); }
    }
    private void saveData() {
        try { Files.createDirectories(dataFile.getParent()); SaveData d = new SaveData(); d.counts = counts; d.bestRanks = bestRanks; Files.writeString(dataFile, GSON.toJson(d)); }
        catch (Exception e) { LOGGER.error("Cannot save case data", e); }
    }

    private enum CaseType { DONATE, MONEY }
    private static class Prize { String label, value, block; int weight, rank; Prize(String l,String v,String b,int w,int r){label=l;value=v;block=b;weight=w;rank=r;} }
    private static class Counts { int donate, money; }
    private static class SaveData { Map<UUID, Counts> counts = new HashMap<>(); Map<UUID,Integer> bestRanks = new HashMap<>(); }
    private static class Spin { final ServerPlayer player; final CaseType type; final List<Prize> track; final int winnerIndex; final String tag; final Prize winner; final int duration; int tick; Spin(ServerPlayer p,CaseType t,List<Prize> tr,int wi,String tag,Prize w,int d){player=p;type=t;track=tr;winnerIndex=wi;this.tag=tag;winner=w;duration=d;} }
}
