package com.cosmic.agentphone;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Rooftop-to-Rooftop Zipline system for Mourning Call!
 *  - Shift + Right-Click Anchor A, then Shift + Right-Click Anchor B (up to 160 blocks) to link a cable.
 *  - Right-Click any linked Anchor to zip across at high speed with sparks, pulley audio & zero fall damage!
 */
public final class ZiplineManager {
    private ZiplineManager() {}

    private static final DustParticleOptions CABLE_DARK = new DustParticleOptions(0x1E293B, 0.85f);
    private static final DustParticleOptions CABLE_GLINT = new DustParticleOptions(0x94A3B8, 0.55f);

    public record ZiplineLink(ServerLevel level, BlockPos a, BlockPos b) {}
    public record ActiveRide(ServerLevel level, Vec3 start, Vec3 end, double totalLen, double progress) {}

    private static final Map<UUID, BlockPos> PENDING_LINK = new ConcurrentHashMap<>();
    private static final List<ZiplineLink> LINKS = new ArrayList<>();
    private static final Map<UUID, ActiveRide> RIDERS = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> NO_FALL_UNTIL = new ConcurrentHashMap<>();
    private static long ticks = 0L;

    public static boolean isRiding(UUID uuid) {
        return RIDERS.containsKey(uuid);
    }

    public static boolean hasFallImmunity(UUID uuid) {
        return RIDERS.containsKey(uuid) || System.currentTimeMillis() < NO_FALL_UNTIL.getOrDefault(uuid, 0L);
    }

    public static void handleAnchorInteract(ServerPlayer player, ServerLevel level, BlockPos pos) {
        // Shift + Right-Click -> Link mode!
        if (player.isShiftKeyDown()) {
            BlockPos first = PENDING_LINK.get(player.getUUID());
            if (first == null || first.equals(pos)) {
                PENDING_LINK.put(player.getUUID(), pos.immutable());
                level.playSound(null, pos, SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.BLOCKS, 0.6f, 1.5f);
                player.displayClientMessage(Component.literal("§b[Zipline] Start anchor locked at " + pos.toShortString() + "! Shift+Right-Click a 2nd Anchor to link."), true);
                return;
            }
            double dist = Math.sqrt(first.distSqr(pos));
            if (dist < 3.0 || dist > 160.0) {
                PENDING_LINK.remove(player.getUUID());
                player.displayClientMessage(Component.literal("§c[Zipline] Anchors must be between 3 and 160 blocks apart!"), true);
                return;
            }
            // Remove existing duplicate link if any
            BlockPos bImm = pos.immutable();
            synchronized (LINKS) {
                LINKS.removeIf(l -> l.level() == level && ((l.a().equals(first) && l.b().equals(bImm)) || (l.a().equals(bImm) && l.b().equals(first))));
                LINKS.add(new ZiplineLink(level, first, bImm));
            }
            PENDING_LINK.remove(player.getUUID());
            level.playSound(null, pos, SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 0.55f, 1.7f);
            player.displayClientMessage(Component.literal("§a[Zipline] LINKED! (" + (int) dist + "m steel cable) — Right-Click either Anchor to ride!"), true);
            return;
        }

        // Normal Right-Click -> Ride the zipline!
        ZiplineLink found = null;
        synchronized (LINKS) {
            for (ZiplineLink l : LINKS) {
                if (l.level() == level && (l.a().equals(pos) || l.b().equals(pos))) {
                    found = l;
                    break;
                }
            }
        }
        if (found == null) {
            player.displayClientMessage(Component.literal("§e[Zipline] Anchor not linked yet! Shift+Right-Click 2 Zipline Anchors to connect them."), true);
            return;
        }

        BlockPos targetPos = found.a().equals(pos) ? found.b() : found.a();
        Vec3 start = Vec3.atCenterOf(pos).add(0, -1.15, 0);
        Vec3 end = Vec3.atCenterOf(targetPos).add(0, -1.15, 0);
        double len = start.distanceTo(end);
        if (len < 1.0) return;

        RIDERS.put(player.getUUID(), new ActiveRide(level, start, end, len, 0.0));
        level.playSound(null, pos, SoundEvents.CHAIN_STEP, SoundSource.PLAYERS, 0.9f, 1.5f);
        FaltAbilityManager.syncState(player);
    }

    public static void removeAnchor(ServerLevel level, BlockPos pos) {
        synchronized (LINKS) {
            LINKS.removeIf(l -> l.level() == level && (l.a().equals(pos) || l.b().equals(pos)));
        }
    }

    public static void dismount(ServerPlayer player) {
        if (RIDERS.remove(player.getUUID()) != null) {
            NO_FALL_UNTIL.put(player.getUUID(), System.currentTimeMillis() + 3000L);
            player.resetFallDistance();
            FaltAbilityManager.syncState(player);
        }
    }

    public static void onDisconnect(ServerPlayer player) {
        RIDERS.remove(player.getUUID());
        PENDING_LINK.remove(player.getUUID());
    }

    public static void tickServer(MinecraftServer server) {
        ticks++;

        // 1. Render visible taut steel zipline cables every 5 ticks!
        if (ticks % 5 == 0) {
            List<ZiplineLink> snapshot;
            synchronized (LINKS) {
                snapshot = new ArrayList<>(LINKS);
            }
            for (ZiplineLink link : snapshot) {
                Vec3 a = Vec3.atCenterOf(link.a()).add(0, 0.35, 0);
                Vec3 b = Vec3.atCenterOf(link.b()).add(0, 0.35, 0);
                double len = a.distanceTo(b);
                int steps = Math.min(120, Math.max(4, (int) (len * 1.4)));
                for (int i = 0; i <= steps; i++) {
                    double t = (double) i / steps;
                    // Subtle catenary sag in middle of cable!
                    double sag = Math.sin(t * Math.PI) * Math.min(1.6, len * 0.025);
                    double x = a.x + (b.x - a.x) * t;
                    double y = a.y + (b.y - a.y) * t - sag;
                    double z = a.z + (b.z - a.z) * t;
                    link.level().sendParticles((i % 7 == 0) ? CABLE_GLINT : CABLE_DARK, x, y, z, 1, 0, 0, 0, 0);
                }
            }
        }

        // 2. Drive active Zipline riders smoothly along cable!
        if (!RIDERS.isEmpty()) {
            List<UUID> finished = new ArrayList<>();
            for (Map.Entry<UUID, ActiveRide> entry : RIDERS.entrySet()) {
                ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
                ActiveRide ride = entry.getValue();
                if (player == null || !player.isAlive() || player.isShiftKeyDown()) {
                    finished.add(entry.getKey());
                    if (player != null) {
                        NO_FALL_UNTIL.put(player.getUUID(), System.currentTimeMillis() + 3000L);
                        player.resetFallDistance();
                    }
                    continue;
                }

                double speedPerTick = 0.85; // ~17 blocks/sec action speed!
                double nextDist = ride.progress() + speedPerTick;
                double t = Math.min(1.0, nextDist / ride.totalLen());
                double sag = Math.sin(t * Math.PI) * Math.min(1.6, ride.totalLen() * 0.025);

                double nx = ride.start().x + (ride.end().x - ride.start().x) * t;
                double ny = ride.start().y + (ride.end().y - ride.start().y) * t - sag;
                double nz = ride.start().z + (ride.end().z - ride.start().z) * t;

                player.resetFallDistance();
                player.setDeltaMovement(Vec3.ZERO);
                player.teleportTo(ride.level(), nx, ny, nz, Set.of(), player.getYRot(), player.getXRot(), false);

                // Metallic sparks above player's pulley!
                if (ticks % 2 == 0) {
                    ride.level().sendParticles(ParticleTypes.CRIT, nx, ny + 1.9, nz, 2, 0.08, 0.05, 0.08, 0.04);
                }
                if (ticks % 6 == 0) {
                    ride.level().playSound(null, player.blockPosition(), SoundEvents.CHAIN_STEP, SoundSource.PLAYERS, 0.55f, 1.85f);
                }

                if (t >= 1.0) {
                    finished.add(entry.getKey());
                    NO_FALL_UNTIL.put(player.getUUID(), System.currentTimeMillis() + 3000L);
                    // Gentle landing hop onto the destination platform
                    player.teleportTo(ride.level(), ride.end().x, ride.end().y + 1.5, ride.end().z, Set.of(), player.getYRot(), player.getXRot(), false);
                    ride.level().playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.PLAYERS, 0.5f, 1.6f);
                } else {
                    RIDERS.put(entry.getKey(), new ActiveRide(ride.level(), ride.start(), ride.end(), ride.totalLen(), nextDist));
                }
            }
            for (UUID uid : finished) {
                RIDERS.remove(uid);
                ServerPlayer sp = server.getPlayerList().getPlayer(uid);
                if (sp != null) FaltAbilityManager.syncState(sp);
            }
        }
    }
}
