package com.cosmic.agentphone;

import com.cosmic.agentphone.net.PhonePayloads;
import com.cosmic.agentphone.voice.AgentVoiceBridge;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.illager.Vindicator;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

public final class PhoneServerManager {
    private PhoneServerManager() {}

    public static final int BILL_VALUE = 100;
    public static final int DEFAULT_BALANCE = 1000;

    public static final class CallSession {
        public final UUID callerId;
        public final UUID calleeId;
        public final String callerDisplay;
        public final String calleeName;
        public volatile boolean active;
        public volatile boolean voiceLinked;

        public CallSession(UUID callerId, UUID calleeId, String callerDisplay, String calleeName) {
            this.callerId = callerId;
            this.calleeId = calleeId;
            this.callerDisplay = callerDisplay;
            this.calleeName = calleeName;
        }
    }

    public record CameraRecord(String id, ServerLevel level, BlockPos pos, Direction facing) {}

    public record CctvReturnState(
            ServerLevel level, double x, double y, double z, float yaw, float pitch,
            boolean wasInvisible, boolean wasInvulnerable,
            ServerLevel camLevel, UUID lensUuid, float baseYaw
    ) {}

    public record HitmanContract(UUID hirerId, String hirerName, UUID targetId, String targetName, int bounty, UUID npcUuid) {}

    private static final Map<UUID, CallSession> CALLS = new ConcurrentHashMap<>();
    private static final Map<UUID, Integer> BALANCES = new ConcurrentHashMap<>();
    private static final Map<String, CameraRecord> CAMERAS = new ConcurrentHashMap<>();
    private static final Map<UUID, CctvReturnState> CCTV_VIEWERS = new ConcurrentHashMap<>();
    private static final Map<BlockPos, Long> ATM_HACK_COOLDOWN = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> SIPHON_COOLDOWN = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> BLACKOUT_COOLDOWN = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> HITMAN_COOLDOWN = new ConcurrentHashMap<>();
    private static final Map<UUID, HitmanContract> ACTIVE_BOUNTIES = new ConcurrentHashMap<>(); // targetUuid -> contract
    private static final Map<UUID, HitmanContract> ACTIVE_NPC_HITMEN = new ConcurrentHashMap<>(); // npcUuid -> contract
    private static final AtomicInteger CAM_SEQ = new AtomicInteger(1);
    private static long serverTicks = 0L;

    // -----------------------------------------------------------------------
    // Sync Helpers
    // -----------------------------------------------------------------------
    public static int getBalance(UUID id) {
        return BALANCES.computeIfAbsent(id, k -> DEFAULT_BALANCE);
    }

    public static void setBalance(ServerPlayer player, int amount, String notice) {
        BALANCES.put(player.getUUID(), Math.max(0, amount));
        ServerPlayNetworking.send(player, new PhonePayloads.BankSyncS2C(getBalance(player.getUUID()), notice));
    }

    public static void syncAllTo(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        if (server == null) return;
        List<String> names = new ArrayList<>();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            names.add(p.getGameProfile().name());
        }
        ServerPlayNetworking.send(player, new PhonePayloads.ContactsSyncS2C(names));
        ServerPlayNetworking.send(player, new PhonePayloads.VoiceStatusS2C(AgentVoiceBridge.isAvailable(), false));
        ServerPlayNetworking.send(player, new PhonePayloads.BankSyncS2C(getBalance(player.getUUID()), ""));
        ServerPlayNetworking.send(player, new PhonePayloads.CamerasSyncS2C(serializeCameras()));
    }

    public static void syncContactsAll(MinecraftServer server) {
        List<String> names = new ArrayList<>();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            names.add(p.getGameProfile().name());
        }
        PhonePayloads.ContactsSyncS2C pkt = new PhonePayloads.ContactsSyncS2C(names);
        PhonePayloads.VoiceStatusS2C vpkt = new PhonePayloads.VoiceStatusS2C(AgentVoiceBridge.isAvailable(), false);
        PhonePayloads.CamerasSyncS2C cpkt = new PhonePayloads.CamerasSyncS2C(serializeCameras());
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            ServerPlayNetworking.send(p, pkt);
            ServerPlayNetworking.send(p, vpkt);
            ServerPlayNetworking.send(p, cpkt);
            ServerPlayNetworking.send(p, new PhonePayloads.BankSyncS2C(getBalance(p.getUUID()), ""));
        }
    }

    private static List<String> serializeCameras() {
        List<String> list = new ArrayList<>();
        for (CameraRecord cam : CAMERAS.values()) {
            list.add(cam.id() + "|" + cam.pos().getX() + "|" + cam.pos().getY() + "|" + cam.pos().getZ());
        }
        return list;
    }

    private static void broadcastCameras(MinecraftServer server) {
        if (server == null) return;
        PhonePayloads.CamerasSyncS2C pkt = new PhonePayloads.CamerasSyncS2C(serializeCameras());
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            ServerPlayNetworking.send(p, pkt);
        }
    }

    // -----------------------------------------------------------------------
    // Security Camera Registry & Live CCTV Spectate
    // -----------------------------------------------------------------------
    public static String registerCamera(ServerLevel level, BlockPos pos, Direction facing) {
        for (CameraRecord existing : CAMERAS.values()) {
            if (existing.level() == level && existing.pos().equals(pos)) {
                return existing.id();
            }
        }
        String id = String.format("CAM-%02d", CAM_SEQ.getAndIncrement());
        CAMERAS.put(id, new CameraRecord(id, level, pos.immutable(), facing));
        broadcastCameras(level.getServer());
        return id;
    }

    public static String getOrRegisterCamera(ServerLevel level, BlockPos pos, Direction facing) {
        return registerCamera(level, pos, facing);
    }

    public static void unregisterCamera(ServerLevel level, BlockPos pos) {
        String removed = null;
        for (Map.Entry<String, CameraRecord> e : CAMERAS.entrySet()) {
            if (e.getValue().level() == level && e.getValue().pos().equals(pos)) {
                removed = e.getKey();
                break;
            }
        }
        if (removed != null) {
            CAMERAS.remove(removed);
            broadcastCameras(level.getServer());
        }
    }

    public static boolean renameNearestCamera(ServerPlayer sp, String newName) {
        String clean = newName.replace("|", "").trim();
        if (clean.isEmpty()) return false;
        CameraRecord best = null;
        double bestDist = 144.0; // 12 blocks
        for (CameraRecord c : CAMERAS.values()) {
            if (c.level() == sp.level()) {
                double d = c.pos().distToCenterSqr(sp.getX(), sp.getY(), sp.getZ());
                if (d < bestDist) {
                    bestDist = d;
                    best = c;
                }
            }
        }
        if (best == null) return false;
        CAMERAS.remove(best.id());
        CAMERAS.put(clean, new CameraRecord(clean, best.level(), best.pos(), best.facing()));
        broadcastCameras(sp.level().getServer());
        return true;
    }

    public static void enterCctv(ServerPlayer player, String camId) {
        CameraRecord cam = CAMERAS.get(camId);
        if (cam == null) {
            ServerPlayNetworking.send(player, new PhonePayloads.HackResultS2C(false, "CCTV OFFLINE", "Camera " + camId + " not found."));
            return;
        }
        // Clean up previous lens if switching directly between cameras
        CctvReturnState existing = CCTV_VIEWERS.get(player.getUUID());
        ServerLevel origLevel = existing != null ? existing.level() : (ServerLevel) player.level();
        double ox = existing != null ? existing.x() : player.getX();
        double oy = existing != null ? existing.y() : player.getY();
        double oz = existing != null ? existing.z() : player.getZ();
        float oyaw = existing != null ? existing.yaw() : player.getYRot();
        float opitch = existing != null ? existing.pitch() : player.getXRot();
        boolean wasInv = existing != null ? existing.wasInvisible() : player.isInvisible();
        boolean wasInvuln = existing != null ? existing.wasInvulnerable() : player.isInvulnerable();

        if (existing != null) {
            Entity oldLens = existing.camLevel().getEntity(existing.lensUuid());
            if (oldLens != null) oldLens.discard();
        }

        // Spawn invisible motorized CCTV lens entity (NO Spectator mode required!)
        Direction dir = cam.facing();
        double cx = cam.pos().getX() + 0.5 + dir.getStepX() * 0.55;
        double cy = cam.pos().getY() - 1.05;
        double cz = cam.pos().getZ() + 0.5 + dir.getStepZ() * 0.55;
        float baseYaw = dir.toYRot();

        ArmorStand lens = EntityType.ARMOR_STAND.create(cam.level(), EntitySpawnReason.COMMAND);
        if (lens == null) {
            ServerPlayNetworking.send(player, new PhonePayloads.HackResultS2C(false, "CCTV ERROR", "Failed to initialize lens feed."));
            return;
        }
        lens.setPos(cx, cy, cz);
        lens.setYRot(baseYaw);
        lens.setYHeadRot(baseYaw);
        lens.setXRot(18.0f);
        lens.setInvisible(true);
        lens.setNoGravity(true);
        lens.setInvulnerable(true);
        lens.setSilent(true);
        cam.level().addFreshEntity(lens);

        CCTV_VIEWERS.put(player.getUUID(), new CctvReturnState(
                origLevel, ox, oy, oz, oyaw, opitch, wasInv, wasInvuln,
                cam.level(), lens.getUUID(), baseYaw
        ));

        player.setInvisible(true);
        player.setInvulnerable(true);
        player.setCamera(lens); // Keeps exact Survival/Creative gamemode — NO Spectator mode!
        ServerPlayNetworking.send(player, new PhonePayloads.CctvStateS2C(true, cam.id() + " [" + cam.pos().getX() + ", " + cam.pos().getZ() + "]"));
        ServerPlayNetworking.send(player, new PhonePayloads.HackResultS2C(true, "CCTV HIJACKED", "Live motorized feed: " + cam.id() + " ([H] or [SHIFT] to exit)"));
    }

    public static void exitCctv(ServerPlayer player) {
        CctvReturnState ret = CCTV_VIEWERS.remove(player.getUUID());
        if (ret == null) return;
        player.setCamera(player);
        Entity lens = ret.camLevel().getEntity(ret.lensUuid());
        if (lens != null) lens.discard();
        player.setInvisible(ret.wasInvisible());
        player.setInvulnerable(ret.wasInvulnerable());
        player.teleportTo(ret.level(), ret.x(), ret.y(), ret.z(), Set.of(), ret.yaw(), ret.pitch(), false);
        ServerPlayNetworking.send(player, new PhonePayloads.CctvStateS2C(false, ""));
    }

    public static void tickServer(MinecraftServer server) {
        serverTicks++;

        // 1. Motorized CCTV sweep + detect vanilla Shift-dismount from camera
        if (!CCTV_VIEWERS.isEmpty()) {
            List<ServerPlayer> toExit = new ArrayList<>();
            for (Map.Entry<UUID, CctvReturnState> entry : CCTV_VIEWERS.entrySet()) {
                ServerPlayer sp = server.getPlayerList().getPlayer(entry.getKey());
                CctvReturnState st = entry.getValue();
                if (sp == null) {
                    Entity lens = st.camLevel().getEntity(st.lensUuid());
                    if (lens != null) lens.discard();
                    CCTV_VIEWERS.remove(entry.getKey());
                    continue;
                }
                Entity lens = st.camLevel().getEntity(st.lensUuid());
                if (lens == null || sp.getCamera() == sp) {
                    toExit.add(sp);
                } else {
                    float sweep = st.baseYaw() + (float) (Math.sin(serverTicks * 0.025) * 26.0);
                    lens.setYRot(sweep);
                    lens.setYHeadRot(sweep);
                    lens.setXRot(18.0f);
                }
            }
            for (ServerPlayer sp : toExit) {
                exitCctv(sp);
            }
        }

        // 2. Keep hired ICA NPC Hitmen locked onto their contracted target!
        if (serverTicks % 20 == 0 && !ACTIVE_NPC_HITMEN.isEmpty()) {
            List<UUID> stale = new ArrayList<>();
            for (Map.Entry<UUID, HitmanContract> entry : ACTIVE_NPC_HITMEN.entrySet()) {
                HitmanContract c = entry.getValue();
                ServerPlayer target = server.getPlayerList().getPlayer(c.targetId());
                if (target == null || !target.isAlive()) continue;
                Entity ent = null;
                for (ServerLevel sl : server.getAllLevels()) {
                    ent = sl.getEntity(entry.getKey());
                    if (ent != null) break;
                }
                if (!(ent instanceof Vindicator hitman) || !hitman.isAlive()) {
                    stale.add(entry.getKey());
                    continue;
                }
                if (hitman.level() == target.level()) {
                    hitman.setTarget(target);
                }
            }
            for (UUID id : stale) ACTIVE_NPC_HITMEN.remove(id);
        }
    }

    public static void onEntityDeath(LivingEntity dead, DamageSource source) {
        MinecraftServer server = dead.level().getServer();
        if (server == null) return;

        // Case 1: Hired NPC Hitman was killed
        HitmanContract deadNpc = ACTIVE_NPC_HITMEN.remove(dead.getUUID());
        if (deadNpc != null) {
            ServerPlayer hirer = server.getPlayerList().getPlayer(deadNpc.hirerId());
            if (hirer != null) {
                ServerPlayNetworking.send(hirer, new PhonePayloads.HackResultS2C(
                        false, "ICA AGENT ELIMINATED", "Hitman targeting " + deadNpc.targetName() + " was neutralized."
                ));
            }
            return;
        }

        // Case 2: A contracted target player died!
        if (dead instanceof ServerPlayer victim) {
            HitmanContract bounty = ACTIVE_BOUNTIES.remove(victim.getUUID());
            if (bounty != null) {
                Entity attacker = source.getEntity();
                ServerPlayer hirer = server.getPlayerList().getPlayer(bounty.hirerId());
                if (attacker instanceof ServerPlayer killer && !killer.getUUID().equals(victim.getUUID())) {
                    int newBal = getBalance(killer.getUUID()) + bounty.bounty();
                    BALANCES.put(killer.getUUID(), newBal);
                    ServerPlayNetworking.send(killer, new PhonePayloads.BankSyncS2C(newBal, "CONTRACT PAID: +$" + bounty.bounty() + " FOR " + victim.getGameProfile().name()));
                    ServerPlayNetworking.send(killer, new PhonePayloads.HackResultS2C(true, "CONTRACT FULFILLED!", "Wired $" + bounty.bounty() + " bounty to your account!"));
                }
                if (hirer != null) {
                    ServerPlayNetworking.send(hirer, new PhonePayloads.HackResultS2C(true, "TARGET ELIMINATED", "ICA contract on " + victim.getGameProfile().name() + " fulfilled."));
                }
            }
            // Dismiss any NPC hitman assigned to this target
            List<UUID> finished = new ArrayList<>();
            for (Map.Entry<UUID, HitmanContract> e : ACTIVE_NPC_HITMEN.entrySet()) {
                if (e.getValue().targetId().equals(victim.getUUID())) {
                    finished.add(e.getKey());
                    for (ServerLevel sl : server.getAllLevels()) {
                        Entity ent = sl.getEntity(e.getKey());
                        if (ent != null) ent.discard();
                    }
                    ServerPlayer hirer = server.getPlayerList().getPlayer(e.getValue().hirerId());
                    if (hirer != null) {
                        ServerPlayNetworking.send(hirer, new PhonePayloads.HackResultS2C(true, "HITMAN MISSION COMPLETE", "Agent 47 eliminated " + victim.getGameProfile().name() + " and vanished."));
                    }
                }
            }
            for (UUID id : finished) ACTIVE_NPC_HITMEN.remove(id);
        }
    }

    // -----------------------------------------------------------------------
    // Banking & Physical ATM Cash Dispenser
    // -----------------------------------------------------------------------
    private static BlockPos findNearbyAtm(ServerPlayer player, int radius) {
        BlockPos center = player.blockPosition();
        BlockPos best = null;
        double bestDist = Double.MAX_VALUE;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dy = -3; dy <= 3; dy++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    BlockPos p = center.offset(dx, dy, dz);
                    if (player.level().getBlockState(p).getBlock() instanceof AtmBlock) {
                        double d = p.distSqr(center);
                        if (d < bestDist) {
                            bestDist = d;
                            best = p.immutable();
                        }
                    }
                }
            }
        }
        return best;
    }

    private static void dispenseCashFromAtm(ServerLevel level, BlockPos atmPos, int bills) {
        BlockState state = level.getBlockState(atmPos);
        Direction dir = state.hasProperty(AtmBlock.FACING) ? state.getValue(AtmBlock.FACING) : Direction.NORTH;
        double sx = atmPos.getX() + 0.5 + dir.getStepX() * 0.7;
        double sy = atmPos.getY() + 0.35;
        double sz = atmPos.getZ() + 0.5 + dir.getStepZ() * 0.7;

        for (int i = 0; i < bills; i++) {
            ItemEntity drop = new ItemEntity(level, sx, sy, sz, new ItemStack(AgentPhoneMod.CASH_BILL, 1));
            double spread = (i - bills / 2.0) * 0.03;
            drop.setDeltaMovement(dir.getStepX() * 0.22 + spread, 0.16 + i * 0.02, dir.getStepZ() * 0.22 - spread);
            drop.setPickUpDelay(8);
            level.addFreshEntity(drop);
        }
        level.playSound(null, atmPos, SoundEvents.DISPENSER_DISPENSE, SoundSource.BLOCKS, 0.9f, 1.3f);
        level.playSound(null, atmPos, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.BLOCKS, 0.7f, 1.5f);
    }

    public static void handleBankAction(ServerPlayer player, PhonePayloads.BankActionC2S pkt) {
        MinecraftServer server = player.level().getServer();
        int bal = getBalance(player.getUUID());
        switch (pkt.action()) {
            case "WITHDRAW" -> {
                int bills = Math.max(1, Math.min(10, pkt.amount() / BILL_VALUE));
                int cost = bills * BILL_VALUE;
                if (bal < cost) {
                    ServerPlayNetworking.send(player, new PhonePayloads.BankSyncS2C(bal, "INSUFFICIENT FUNDS ($" + bal + ")"));
                    return;
                }
                BlockPos atmPos = findNearbyAtm(player, 8);
                BALANCES.put(player.getUUID(), bal - cost);
                if (atmPos != null && player.level() instanceof ServerLevel sl) {
                    dispenseCashFromAtm(sl, atmPos, bills);
                    ServerPlayNetworking.send(player, new PhonePayloads.BankSyncS2C(bal - cost, "ATM DISPENSED $" + cost + " CASH!"));
                } else {
                    player.getInventory().add(new ItemStack(AgentPhoneMod.CASH_BILL, bills));
                    player.level().playSound(null, player.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.6f, 1.4f);
                    ServerPlayNetworking.send(player, new PhonePayloads.BankSyncS2C(bal - cost, "WITHDREW $" + cost + " TO INVENTORY"));
                }
            }
            case "DEPOSIT" -> {
                int billsFound = 0;
                for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                    ItemStack st = player.getInventory().getItem(i);
                    if (st.is(AgentPhoneMod.CASH_BILL)) {
                        billsFound += st.getCount();
                        st.setCount(0);
                    }
                }
                if (billsFound <= 0) {
                    ServerPlayNetworking.send(player, new PhonePayloads.BankSyncS2C(bal, "NO CASH BILLS IN INVENTORY"));
                    return;
                }
                int added = billsFound * BILL_VALUE;
                BALANCES.put(player.getUUID(), bal + added);
                player.level().playSound(null, player.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.7f, 1.7f);
                ServerPlayNetworking.send(player, new PhonePayloads.BankSyncS2C(bal + added, "DEPOSITED $" + added + " INTO BANK!"));
            }
            case "TRANSFER" -> {
                int amt = Math.max(100, pkt.amount());
                if (server == null) return;
                ServerPlayer target = server.getPlayerList().getPlayerByName(pkt.target());
                if (target == null || target.getUUID().equals(player.getUUID())) {
                    ServerPlayNetworking.send(player, new PhonePayloads.BankSyncS2C(bal, "TARGET OFFLINE / INVALID"));
                    return;
                }
                if (bal < amt) {
                    ServerPlayNetworking.send(player, new PhonePayloads.BankSyncS2C(bal, "INSUFFICIENT FUNDS"));
                    return;
                }
                BALANCES.put(player.getUUID(), bal - amt);
                int tBal = getBalance(target.getUUID()) + amt;
                BALANCES.put(target.getUUID(), tBal);
                ServerPlayNetworking.send(player, new PhonePayloads.BankSyncS2C(bal - amt, "WIRED $" + amt + " TO " + target.getGameProfile().name()));
                ServerPlayNetworking.send(target, new PhonePayloads.BankSyncS2C(tBal, "RECEIVED $" + amt + " FROM " + player.getGameProfile().name()));
            }
            default -> {}
        }
    }

    // -----------------------------------------------------------------------
    // Watch Dogs Hacking Suite (ATM Jackpot, CCTV Hijack, GPS Signal Trace)
    // -----------------------------------------------------------------------
    public static void handleHackAction(ServerPlayer player, PhonePayloads.HackActionC2S pkt) {
        MinecraftServer server = player.level().getServer();
        switch (pkt.action()) {
            case "HACK_ATM" -> {
                BlockPos atmPos = findNearbyAtm(player, 10);
                if (atmPos == null || !(player.level() instanceof ServerLevel sl)) {
                    ServerPlayNetworking.send(player, new PhonePayloads.HackResultS2C(false, "NO ATM IN RANGE", "Move within 10 blocks of a Bank ATM."));
                    return;
                }
                long now = System.currentTimeMillis();
                long last = ATM_HACK_COOLDOWN.getOrDefault(atmPos, 0L);
                if (now - last < 15000L) {
                    long rem = (15000L - (now - last)) / 1000L + 1;
                    ServerPlayNetworking.send(player, new PhonePayloads.HackResultS2C(false, "ATM LOCKDOWN", "Security rebooting... retry in " + rem + "s"));
                    return;
                }
                ATM_HACK_COOLDOWN.put(atmPos, now);
                dispenseCashFromAtm(sl, atmPos, 5); // Spews $500 in physical cash bills!
                sl.playSound(null, atmPos, SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 1.0f, 1.4f);
                ServerPlayNetworking.send(player, new PhonePayloads.HackResultS2C(true, "ATM JACKPOT EXPLOIT!", "Dispensed $500 physical cash from ATM!"));
            }
            case "HACK_CAM" -> enterCctv(player, pkt.target());
            case "EXIT_CAM" -> exitCctv(player);
            case "TRACE_PLAYER" -> {
                if (server == null) return;
                ServerPlayer target = server.getPlayerList().getPlayerByName(pkt.target());
                if (target == null) {
                    ServerPlayNetworking.send(player, new PhonePayloads.HackResultS2C(false, "TRACE FAILED", "Signal lost: " + pkt.target() + " offline."));
                    return;
                }
                int tx = target.blockPosition().getX();
                int ty = target.blockPosition().getY();
                int tz = target.blockPosition().getZ();
                int dist = (int) Math.round(Math.sqrt(target.distanceToSqr(player)));
                String dim = target.level().dimension().identifier().getPath().toUpperCase();
                ServerPlayNetworking.send(player, new PhonePayloads.WaypointPushS2C("TRACE:" + target.getGameProfile().name(), tx, ty, tz, "SIGNAL HACK"));
                ServerPlayNetworking.send(player, new PhonePayloads.HackResultS2C(
                        true,
                        "SIGNAL LOCKED: " + target.getGameProfile().name(),
                        "X:" + tx + " Y:" + ty + " Z:" + tz + " (" + dist + "m · " + dim + ")"
                ));
            }
            case "SIPHON_BANK" -> {
                if (server == null) return;
                long now = System.currentTimeMillis();
                long last = SIPHON_COOLDOWN.getOrDefault(player.getUUID(), 0L);
                if (now - last < 30000L) {
                    long rem = (30000L - (now - last)) / 1000L + 1;
                    ServerPlayNetworking.send(player, new PhonePayloads.HackResultS2C(false, "FIREWALL ACTIVE", "Proxy cooling down... retry in " + rem + "s"));
                    return;
                }
                ServerPlayer target = server.getPlayerList().getPlayerByName(pkt.target());
                if (target == null || target.getUUID().equals(player.getUUID())) {
                    ServerPlayNetworking.send(player, new PhonePayloads.HackResultS2C(false, "SIPHON FAILED", "Invalid or offline target: " + pkt.target()));
                    return;
                }
                int tBal = getBalance(target.getUUID());
                int steal = Math.min(150, tBal);
                if (steal <= 0) {
                    ServerPlayNetworking.send(player, new PhonePayloads.HackResultS2C(false, "EMPTY ACCOUNT", target.getGameProfile().name() + " has $0 in bank."));
                    return;
                }
                SIPHON_COOLDOWN.put(player.getUUID(), now);
                int hBal = getBalance(player.getUUID()) + steal;
                BALANCES.put(target.getUUID(), tBal - steal);
                BALANCES.put(player.getUUID(), hBal);
                ServerPlayNetworking.send(player, new PhonePayloads.BankSyncS2C(hBal, "SIPHONED $" + steal + " FROM " + target.getGameProfile().name()));
                ServerPlayNetworking.send(player, new PhonePayloads.HackResultS2C(true, "BANK SIPHON COMPLETE", "Extracted $" + steal + " from " + target.getGameProfile().name() + " via TOR proxy!"));
                ServerPlayNetworking.send(target, new PhonePayloads.BankSyncS2C(tBal - steal, "INTRUSION ALERT: -$" + steal + " UNAUTHORIZED WIRE!"));
                ServerPlayNetworking.send(target, new PhonePayloads.HackResultS2C(false, "SECURITY BREACH!", "An unknown hacker siphoned $" + steal + " from your account!"));
            }
            case "EMP_BLACKOUT" -> {
                if (server == null || !(player.level() instanceof ServerLevel sl)) return;
                long now = System.currentTimeMillis();
                long last = BLACKOUT_COOLDOWN.getOrDefault(player.getUUID(), 0L);
                if (now - last < 25000L) {
                    long rem = (25000L - (now - last)) / 1000L + 1;
                    ServerPlayNetworking.send(player, new PhonePayloads.HackResultS2C(false, "EMP RECHARGING", "Capacitors charging... retry in " + rem + "s"));
                    return;
                }
                BLACKOUT_COOLDOWN.put(player.getUUID(), now);
                int affected = 0;
                for (ServerPlayer other : server.getPlayerList().getPlayers()) {
                    if (other.level() == sl && !other.getUUID().equals(player.getUUID()) && other.distanceToSqr(player) <= 24.0 * 24.0) {
                        other.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 110, 0, false, false));
                        other.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 45, 0, false, false));
                        ServerPlayNetworking.send(other, new PhonePayloads.HackResultS2C(false, "GRID BLACKOUT!", "Local power grid disabled by remote EMP!"));
                        affected++;
                    }
                }
                sl.playSound(null, player.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 1.0f, 0.55f);
                ServerPlayNetworking.send(player, new PhonePayloads.HackResultS2C(true, "EMP BLACKOUT TRIGGERED", "24m power grid cut (" + affected + " target(s) blinded for 5s)"));
            }
            case "HIRE_HITMAN" -> {
                if (server == null) return;
                int fee = 500;
                long now = System.currentTimeMillis();
                long last = HITMAN_COOLDOWN.getOrDefault(player.getUUID(), 0L);
                if (now - last < 30000L) {
                    long rem = (30000L - (now - last)) / 1000L + 1;
                    ServerPlayNetworking.send(player, new PhonePayloads.HackResultS2C(false, "ICA DISPATCH BUSY", "Next assassin available in " + rem + "s"));
                    return;
                }
                int bal = getBalance(player.getUUID());
                if (bal < fee) {
                    ServerPlayNetworking.send(player, new PhonePayloads.HackResultS2C(false, "INSUFFICIENT FUNDS", "Hiring an ICA Hitman costs $" + fee + " (Balance: $" + bal + ")"));
                    return;
                }
                ServerPlayer target = server.getPlayerList().getPlayerByName(pkt.target());
                if (target == null || !(target.level() instanceof ServerLevel tLevel)) {
                    ServerPlayNetworking.send(player, new PhonePayloads.HackResultS2C(false, "TARGET OFFLINE", "Cannot dispatch hitman to " + pkt.target()));
                    return;
                }
                Vindicator hitman = EntityType.VINDICATOR.create(tLevel, EntitySpawnReason.COMMAND);
                if (hitman == null) return;

                double angle = Math.random() * Math.PI * 2.0;
                double dist = 14.0 + Math.random() * 6.0;
                int sx = (int) Math.round(target.getX() + Math.cos(angle) * dist);
                int sz = (int) Math.round(target.getZ() + Math.sin(angle) * dist);
                int sy = tLevel.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, sx, sz);
                if (Math.abs(sy - target.getY()) > 12) sy = target.blockPosition().getY();

                hitman.setPos(sx + 0.5, sy, sz + 0.5);
                hitman.setCustomName(Component.literal("§4[ICA HITMAN] Agent 47"));
                hitman.setCustomNameVisible(true);
                hitman.setPersistenceRequired();

                // Dress in sleek black ICA tuxedo suit + combat blade
                ItemStack suitChest = new ItemStack(Items.LEATHER_CHESTPLATE);
                suitChest.set(DataComponents.DYED_COLOR, new DyedItemColor(0x111827));
                ItemStack suitLegs = new ItemStack(Items.LEATHER_LEGGINGS);
                suitLegs.set(DataComponents.DYED_COLOR, new DyedItemColor(0x0F172A));
                ItemStack suitBoots = new ItemStack(Items.LEATHER_BOOTS);
                suitBoots.set(DataComponents.DYED_COLOR, new DyedItemColor(0x090D16));
                ItemStack blade = new ItemStack(Items.IRON_SWORD);
                blade.set(DataComponents.CUSTOM_NAME, Component.literal("§cICA Combat Blade"));

                hitman.setItemSlot(EquipmentSlot.CHEST, suitChest);
                hitman.setItemSlot(EquipmentSlot.LEGS, suitLegs);
                hitman.setItemSlot(EquipmentSlot.FEET, suitBoots);
                hitman.setItemSlot(EquipmentSlot.MAINHAND, blade);
                hitman.addEffect(new MobEffectInstance(MobEffects.SPEED, 6000, 0, false, false));
                hitman.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 6000, 0, false, false));
                hitman.setTarget(target);
                tLevel.addFreshEntity(hitman);

                HITMAN_COOLDOWN.put(player.getUUID(), now);
                BALANCES.put(player.getUUID(), bal - fee);
                ACTIVE_NPC_HITMEN.put(hitman.getUUID(), new HitmanContract(
                        player.getUUID(), player.getGameProfile().name(),
                        target.getUUID(), target.getGameProfile().name(), fee, hitman.getUUID()
                ));

                tLevel.playSound(null, target.blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 0.45f, 1.4f);
                ServerPlayNetworking.send(player, new PhonePayloads.BankSyncS2C(bal - fee, "ICA HITMAN DISPATCHED (-$" + fee + ")"));
                ServerPlayNetworking.send(player, new PhonePayloads.HackResultS2C(true, "HITMAN DEPLOYED!", "Agent 47 is stalking " + target.getGameProfile().name() + "!"));
                ServerPlayNetworking.send(target, new PhonePayloads.IntelPushS2C(
                        "CONTRACT OPEN ON YOU",
                        "An anonymous client paid $500 to dispatch an ICA Hitman to your location. Watch your back.",
                        "RED ALERT // ICA"
                ));
            }
            case "POST_BOUNTY" -> {
                if (server == null) return;
                String[] parts = pkt.target().split("\\|");
                String targetName = parts[0].trim();
                int bounty = 500;
                if (parts.length >= 2) {
                    try { bounty = Math.max(200, Math.min(5000, Integer.parseInt(parts[1].trim()))); } catch (NumberFormatException ignored) {}
                }
                int bal = getBalance(player.getUUID());
                if (bal < bounty) {
                    ServerPlayNetworking.send(player, new PhonePayloads.HackResultS2C(false, "INSUFFICIENT FUNDS", "Need $" + bounty + " to post ICA bounty."));
                    return;
                }
                ServerPlayer target = server.getPlayerList().getPlayerByName(targetName);
                if (target == null) {
                    ServerPlayNetworking.send(player, new PhonePayloads.HackResultS2C(false, "TARGET OFFLINE", targetName + " is not online."));
                    return;
                }
                BALANCES.put(player.getUUID(), bal - bounty);
                ACTIVE_BOUNTIES.put(target.getUUID(), new HitmanContract(
                        player.getUUID(), player.getGameProfile().name(),
                        target.getUUID(), target.getGameProfile().name(), bounty, null
                ));
                ServerPlayNetworking.send(player, new PhonePayloads.BankSyncS2C(bal - bounty, "POSTED $" + bounty + " BOUNTY ON " + target.getGameProfile().name()));
                ServerPlayNetworking.send(player, new PhonePayloads.HackResultS2C(true, "BOUNTY CONTRACT LIVE", "$" + bounty + " reward posted for " + target.getGameProfile().name() + "!"));

                PhonePayloads.IntelPushS2C contractDossier = new PhonePayloads.IntelPushS2C(
                        "ICA BOUNTY: " + target.getGameProfile().name().toUpperCase(),
                        "ACTIVE HIT CONTRACT: Eliminate " + target.getGameProfile().name() + " to automatically receive $" + bounty + " wired straight to your Bank account!",
                        "ICA CONTRACT // $" + bounty
                );
                for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                    if (!p.getUUID().equals(target.getUUID())) {
                        ServerPlayNetworking.send(p, contractDossier);
                    } else {
                        ServerPlayNetworking.send(p, new PhonePayloads.HackResultS2C(false, "BOUNTY ON YOUR HEAD!", "Someone posted a $" + bounty + " hit contract on you!"));
                    }
                }
            }
            default -> {}
        }
    }

    // -----------------------------------------------------------------------
    // Useless Dark-Web Black Market (Strictly Comedic Gag Items!)
    // -----------------------------------------------------------------------
    public static void handleBlackMarketBuy(ServerPlayer player, String itemId) {
        record GagItem(String name, String lore, int price, ItemStack template) {}
        GagItem gag = switch (itemId) {
            case "tactical_brick" -> new GagItem("Tactical Brick", "Aerodynamic masonry. Does literally nothing.", 250, new ItemStack(Items.BRICK));
            case "luxury_dirt" -> new GagItem("Suspiciously Expensive Dirt", "Artisanal hand-forged organic soil.", 999, new ItemStack(Items.DIRT));
            case "broken_cloak" -> new GagItem("Invisible Cloak (Broken)", "Just an empty tunic. Zero stealth. No refunds.", 1500, new ItemStack(Items.LEATHER_CHESTPLATE));
            case "fake_resurrection" -> new GagItem("Fake Resurrection Potion", "Tastes like pond water. Definitely won't revive anyone.", 2500, new ItemStack(Items.GLASS_BOTTLE));
            case "rubber_duck" -> new GagItem("Agent 47's Rubber Duck", "Squeaks ominously. Strictly decorative.", 470, new ItemStack(Items.YELLOW_DYE));
            case "ping_pong" -> new GagItem("Certified Ping-Pong Paddle", "I'm nice at ping pong.", 500, new ItemStack(Items.WOODEN_SHOVEL));
            case "quantum_usb" -> new GagItem("Quantum USB Drive", "Contains 47 TB of encrypted Rickrolls. Completely useless.", 777, new ItemStack(Items.AMETHYST_SHARD));
            default -> null;
        };
        if (gag == null) return;

        int bal = getBalance(player.getUUID());
        if (bal < gag.price()) {
            ServerPlayNetworking.send(player, new PhonePayloads.BankSyncS2C(bal, "DARKNET DECLINED — NEED $" + gag.price()));
            return;
        }
        BALANCES.put(player.getUUID(), bal - gag.price());
        ItemStack stack = gag.template().copy();
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("§c" + gag.name()));
        stack.set(DataComponents.LORE, new ItemLore(List.of(
                Component.literal("§7" + gag.lore()),
                Component.literal("§8[ICA DARKNET · CERTIFIED USELESS]")
        )));
        player.getInventory().add(stack);
        player.level().playSound(null, player.blockPosition(), SoundEvents.VILLAGER_CELEBRATE, SoundSource.PLAYERS, 0.6f, 0.85f);
        ServerPlayNetworking.send(player, new PhonePayloads.BankSyncS2C(bal - gag.price(), "DARKNET DELIVERED: " + gag.name()));
    }

    // -----------------------------------------------------------------------
    // Waypoint Sharing
    // -----------------------------------------------------------------------
    public static void handleShareWaypoint(ServerPlayer sender, PhonePayloads.ShareWaypointC2S pkt) {
        MinecraftServer server = sender.level().getServer();
        if (server == null) return;
        ServerPlayer target = server.getPlayerList().getPlayerByName(pkt.target());
        if (target == null) return;
        ServerPlayNetworking.send(target, new PhonePayloads.WaypointPushS2C(
                pkt.wpName(), pkt.x(), pkt.y(), pkt.z(), sender.getGameProfile().name()
        ));
    }

    // -----------------------------------------------------------------------
    // SMS, Voice Calling & Burner Wipe
    // -----------------------------------------------------------------------
    public static void handleCallOption(ServerPlayer player, PhonePayloads.CallOptionC2S pkt) {
        switch (pkt.option()) {
            case "MUTE" -> AgentVoiceBridge.setMuted(player.getUUID(), pkt.enabled());
            case "SPEAKER" -> AgentVoiceBridge.setSpeakerphone(player.getUUID(), pkt.enabled());
            case "FILTER" -> AgentVoiceBridge.setPhoneFilter(player.getUUID(), pkt.enabled());
            default -> {}
        }
    }

    public static void handleSendSms(ServerPlayer sender, PhonePayloads.SendSmsC2S pkt) {
        MinecraftServer server = sender.level().getServer();
        if (server == null) return;
        String text = pkt.text().trim();
        if (text.isEmpty()) return;
        if (text.length() > 240) text = text.substring(0, 240);

        String realSender = sender.getGameProfile().name();
        String alias = pkt.senderAlias().trim().isEmpty() ? realSender : pkt.senderAlias().trim();
        if (alias.length() > 24) alias = alias.substring(0, 24);

        ServerPlayer target = server.getPlayerList().getPlayerByName(pkt.targetName());
        if (target == null) {
            ServerPlayNetworking.send(sender, new PhonePayloads.ReceiveSmsS2C(
                    pkt.targetName(), "SYSTEM", "Delivery failed: " + pkt.targetName() + " is offline.", false
            ));
            return;
        }

        String targetName = target.getGameProfile().name();
        ServerPlayNetworking.send(sender, new PhonePayloads.ReceiveSmsS2C(targetName, alias, text, true));
        if (!target.getUUID().equals(sender.getUUID())) {
            String peerKey = alias.equals(realSender) ? realSender : alias;
            ServerPlayNetworking.send(target, new PhonePayloads.ReceiveSmsS2C(peerKey, alias, text, false));
        }
    }

    public static void handleScriptedSms(String fromAlias, ServerPlayer target, String text) {
        ServerPlayNetworking.send(target, new PhonePayloads.ReceiveSmsS2C(fromAlias, fromAlias, text, false));
    }

    public static void handleScriptedCall(String fromAlias, ServerPlayer target) {
        endCallFor(target, "ENDED");
        CallSession session = new CallSession(null, target.getUUID(), fromAlias, target.getGameProfile().name());
        CALLS.put(target.getUUID(), session);
        ServerPlayNetworking.send(target, new PhonePayloads.CallStateS2C("RINGING_IN", fromAlias, fromAlias, false));
    }

    public static void handleCallAction(ServerPlayer player, PhonePayloads.CallActionC2S pkt) {
        MinecraftServer server = player.level().getServer();
        if (server == null) return;

        switch (pkt.action()) {
            case "DIAL" -> {
                ServerPlayer target = server.getPlayerList().getPlayerByName(pkt.targetName());
                if (target == null || target.getUUID().equals(player.getUUID())) {
                    ServerPlayNetworking.send(player, new PhonePayloads.CallStateS2C("BUSY", pkt.targetName(), "UNREACHABLE", false));
                    return;
                }
                if (CALLS.containsKey(player.getUUID()) || CALLS.containsKey(target.getUUID())) {
                    ServerPlayNetworking.send(player, new PhonePayloads.CallStateS2C("BUSY", pkt.targetName(), "LINE BUSY", false));
                    return;
                }
                String realName = player.getGameProfile().name();
                String display = pkt.callerAlias().trim().isEmpty() ? realName : pkt.callerAlias().trim();
                CallSession session = new CallSession(player.getUUID(), target.getUUID(), display, target.getGameProfile().name());
                CALLS.put(player.getUUID(), session);
                CALLS.put(target.getUUID(), session);

                ServerPlayNetworking.send(player, new PhonePayloads.CallStateS2C("RINGING_OUT", target.getGameProfile().name(), target.getGameProfile().name(), false));
                ServerPlayNetworking.send(target, new PhonePayloads.CallStateS2C("RINGING_IN", realName, display, false));
            }
            case "ACCEPT" -> {
                CallSession session = CALLS.get(player.getUUID());
                if (session == null || session.active) return;
                if (!player.getUUID().equals(session.calleeId)) return;

                session.active = true;
                if (session.callerId != null) {
                    ServerPlayer caller = server.getPlayerList().getPlayer(session.callerId);
                    boolean linked = AgentVoiceBridge.connectCall(session.callerId, session.calleeId);
                    session.voiceLinked = linked;
                    ServerPlayNetworking.send(player, new PhonePayloads.CallStateS2C("ACTIVE", session.callerDisplay, session.callerDisplay, linked));
                    if (caller != null) {
                        ServerPlayNetworking.send(caller, new PhonePayloads.CallStateS2C("ACTIVE", session.calleeName, session.calleeName, linked));
                    }
                } else {
                    ServerPlayNetworking.send(player, new PhonePayloads.CallStateS2C("ACTIVE", session.callerDisplay, session.callerDisplay, false));
                }
            }
            case "DECLINE", "HANGUP" -> endCallFor(player, "ENDED");
            default -> {}
        }
    }

    public static void endCallFor(ServerPlayer player, String reason) {
        CallSession session = CALLS.remove(player.getUUID());
        if (session == null) return;

        MinecraftServer server = player.level().getServer();
        UUID otherId = player.getUUID().equals(session.callerId) ? session.calleeId : session.callerId;

        if (session.voiceLinked) {
            AgentVoiceBridge.endCall(session.callerId, session.calleeId);
        }
        ServerPlayNetworking.send(player, new PhonePayloads.CallStateS2C(reason, "", "", false));

        if (otherId != null) {
            CALLS.remove(otherId);
            if (server != null) {
                ServerPlayer other = server.getPlayerList().getPlayer(otherId);
                if (other != null) {
                    ServerPlayNetworking.send(other, new PhonePayloads.CallStateS2C(reason, "", "", false));
                }
            }
        }
    }

    public static void handleBurnerWipe(ServerPlayer player, boolean destroyHeld) {
        endCallFor(player, "ENDED");
        exitCctv(player);
        if (destroyHeld) {
            ItemStack main = player.getMainHandItem();
            if (main.getItem() instanceof AgentPhoneItem phone && phone.isBurner()) {
                main.shrink(1);
            } else {
                ItemStack off = player.getOffhandItem();
                if (off.getItem() instanceof AgentPhoneItem phone && phone.isBurner()) {
                    off.shrink(1);
                }
            }
        }
        player.level().playSound(null, player.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.8f, 1.35f);
        ServerPlayNetworking.send(player, new PhonePayloads.BurnerWipeS2C("DEVICE WIPED — ALL LOCAL LOGS PURGED"));
    }

    public static void onDisconnect(ServerPlayer player) {
        endCallFor(player, "ENDED");
        exitCctv(player);
    }
}
