package com.cosmic.agentphone;

import com.cosmic.agentphone.net.MourningPayloads;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;
import net.minecraft.server.players.UserBanList;
import net.minecraft.server.players.UserBanListEntry;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Hardcore Resurrection Vector (The Basketball!) for Mourning Call:
 *  - Tracks every player who died in Hardcore OR was banned from the server on death
 *  - Opens a clean GUI listing all departed/banned players
 *  - Clicking a name unbans them, restores them to Survival Mode, and plays a 6.5-second
 *    overdramatic film-style resurrection ritual with visual lightning strikes & thunder!
 */
public final class ResurrectionManager {
    private ResurrectionManager() {}

    private static final DustParticleOptions GOLD_ENERGY    = new DustParticleOptions(0xFACC15, 1.8f);
    private static final DustParticleOptions CRIMSON_ENERGY = new DustParticleOptions(0xEF4444, 1.7f);
    private static final DustParticleOptions WHITE_ENERGY   = new DustParticleOptions(0xF8FAFC, 1.5f);

    public record PendingRevive(ServerLevel level, double x, double y, double z) {}

    public static final class ActiveRitual {
        public final ServerLevel level;
        public final double x, y, z;
        public final String targetName;
        public int tick = 0;

        public ActiveRitual(ServerLevel level, double x, double y, double z, String targetName) {
            this.level = level;
            this.x = x;
            this.y = y;
            this.z = z;
            this.targetName = targetName;
        }
    }

    public record MachineAnchor(ServerLevel level, BlockPos center) {}

    private static final Set<String> FALLEN_NAMES = ConcurrentHashMap.newKeySet();
    private static final Map<String, PendingRevive> PENDING_ON_JOIN = new ConcurrentHashMap<>();
    private static final List<ActiveRitual> ACTIVE_RITUALS = new ArrayList<>();
    private static final List<MachineAnchor> MACHINES = new ArrayList<>();
    private static long idleTicks = 0L;

    public static void registerMachine(ServerLevel level, BlockPos pos) {
        BlockPos imm = pos.immutable();
        synchronized (MACHINES) {
            MACHINES.removeIf(m -> m.level() == level && m.center().equals(imm));
            MACHINES.add(new MachineAnchor(level, imm));
        }
    }

    public static void unregisterMachine(ServerLevel level, BlockPos pos) {
        synchronized (MACHINES) {
            MACHINES.removeIf(m -> m.level() == level && m.center().distSqr(pos) <= 36.0);
        }
    }

    /**
     * Constructs the GIANT 9x9x9 Beacon + 4 Corner Tesla Pylon Resurrection Contraption!
     */
    public static void buildGiantContraption(ServerLevel level, BlockPos origin) {
        // Center of the 9x9 contraption sits 3 blocks behind the placed console, or right at origin!
        BlockPos c = origin.immutable();

        // Clear chamber interior above floor (9x9x8)
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                for (int dy = 0; dy <= 8; dy++) {
                    level.setBlockAndUpdate(c.offset(dx, dy, dz), Blocks.AIR.defaultBlockState());
                }
            }
        }

        // 1. Live 3x3 Iron/Gold Beacon Pyramid UNDER the center (y-2 = 3x3 iron, y-1 = BEACON + gold ring)
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                level.setBlockAndUpdate(c.offset(dx, -2, dz), Blocks.IRON_BLOCK.defaultBlockState());
            }
        }
        // 9x9 Reactor Floor at y-1
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                boolean rim = Math.abs(dx) == 4 || Math.abs(dz) == 4;
                boolean innerGold = Math.abs(dx) <= 2 && Math.abs(dz) <= 2 && (Math.abs(dx) == 2 || Math.abs(dz) == 2);
                boolean cross = (dx == 0 || dz == 0) && Math.abs(dx) <= 3 && Math.abs(dz) <= 3;
                if (dx == 0 && dz == 0) {
                    level.setBlockAndUpdate(c.offset(0, -1, 0), Blocks.BEACON.defaultBlockState());
                } else if (rim) {
                    level.setBlockAndUpdate(c.offset(dx, -1, dz), Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState());
                } else if (innerGold) {
                    level.setBlockAndUpdate(c.offset(dx, -1, dz), Blocks.GOLD_BLOCK.defaultBlockState());
                } else if (cross) {
                    level.setBlockAndUpdate(c.offset(dx, -1, dz), Blocks.SEA_LANTERN.defaultBlockState());
                } else {
                    level.setBlockAndUpdate(c.offset(dx, -1, dz), Blocks.POLISHED_BLACKSTONE.defaultBlockState());
                }
            }
        }

        // Crimson Stained Glass lens right over the Beacon -> shoots a towering RED beam into the sky!
        level.setBlockAndUpdate(c, Blocks.RED_STAINED_GLASS.defaultBlockState());

        // 2. 4 Towering 7-Block Corner Tesla Pylons at (+-4, +-4)
        int[][] corners = {{-4, -4}, {4, -4}, {-4, 4}, {4, 4}};
        for (int[] co : corners) {
            int cx = co[0], cz = co[1];
            level.setBlockAndUpdate(c.offset(cx, 0, cz), Blocks.CRYING_OBSIDIAN.defaultBlockState());
            level.setBlockAndUpdate(c.offset(cx, 1, cz), Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState());
            level.setBlockAndUpdate(c.offset(cx, 2, cz), Blocks.GOLD_BLOCK.defaultBlockState());
            level.setBlockAndUpdate(c.offset(cx, 3, cz), Blocks.CRYING_OBSIDIAN.defaultBlockState());
            level.setBlockAndUpdate(c.offset(cx, 4, cz), Blocks.SEA_LANTERN.defaultBlockState());
            level.setBlockAndUpdate(c.offset(cx, 5, cz), Blocks.GOLD_BLOCK.defaultBlockState());
            level.setBlockAndUpdate(c.offset(cx, 6, cz), Blocks.END_ROD.defaultBlockState());
            // Glowing conduit struts pointing inward toward the central beam!
            int ix = cx > 0 ? cx - 1 : cx + 1;
            int iz = cz > 0 ? cz - 1 : cz + 1;
            level.setBlockAndUpdate(c.offset(ix, 5, iz), Blocks.IRON_BARS.defaultBlockState());
            level.setBlockAndUpdate(c.offset(ix, 4, iz), Blocks.SOUL_LANTERN.defaultBlockState());
        }

        // 3. Elevated Overhead Containment Halo Ring at y+6 (leaves center 3x3 open for the sky Beacon beam!)
        for (int d = -3; d <= 3; d++) {
            level.setBlockAndUpdate(c.offset(d, 6, -4), Blocks.IRON_BARS.defaultBlockState());
            level.setBlockAndUpdate(c.offset(d, 6, 4), Blocks.IRON_BARS.defaultBlockState());
            level.setBlockAndUpdate(c.offset(-4, 6, d), Blocks.IRON_BARS.defaultBlockState());
            level.setBlockAndUpdate(c.offset(4, 6, d), Blocks.IRON_BARS.defaultBlockState());
        }
        // Hanging iron chains + soul lanterns on the 4 cardinal arches
        int[][] cardinals = {{0, -4}, {0, 4}, {-4, 0}, {4, 0}};
        for (int[] ca : cardinals) {
            level.setBlockAndUpdate(c.offset(ca[0], 5, ca[1]), Blocks.IRON_CHAIN.defaultBlockState());
            level.setBlockAndUpdate(c.offset(ca[0], 4, ca[1]), Blocks.SOUL_LANTERN.defaultBlockState());
        }

        // 4. Mount the Glowing Resurrection Machine Core Console at the front edge (0, 0, 4)!
        level.setBlockAndUpdate(c.offset(0, 0, 4), AgentPhoneMod.RESURRECTION_MACHINE_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(c.offset(0, 0, -4), AgentPhoneMod.RESURRECTION_MACHINE_BLOCK.defaultBlockState());
        registerMachine(level, c);

        // Dramatic activation flash across all 4 Tesla Pylons!
        for (int[] co : corners) {
            spawnVisualLightning(level, c.getX() + co[0] + 0.5, c.getY() + 6.5, c.getZ() + co[1] + 0.5);
        }
    }

    public static void recordPlayerDeath(ServerPlayer dead) {
        FALLEN_NAMES.add(dead.getGameProfile().name());
    }

    public static void addFallenManually(String name) {
        if (name != null && !name.trim().isEmpty()) {
            FALLEN_NAMES.add(name.trim());
        }
    }

    public static List<String> collectFallenPlayers(MinecraftServer server) {
        LinkedHashSet<String> result = new LinkedHashSet<>();
        // 1. All players currently on the server's Ban List (Hardcore death-bans!)
        UserBanList bans = server.getPlayerList().getBans();
        for (UserBanListEntry entry : bans.getEntries()) {
            NameAndId user = entry.getUser();
            if (user != null && user.name() != null && !user.name().isEmpty()) {
                result.add(user.name());
            }
        }
        // 2. Any online players stuck in Hardcore Spectator mode
        for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
            if (sp.gameMode() == GameType.SPECTATOR) {
                result.add(sp.getGameProfile().name());
            }
        }
        // 3. Previously recorded deaths / director-added fallen names
        result.addAll(FALLEN_NAMES);
        return new ArrayList<>(result);
    }

    public static void openGuiFor(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        if (server == null) return;
        List<String> fallen = collectFallenPlayers(server);
        ServerPlayNetworking.send(player, new MourningPayloads.OpenResurrectionS2C(fallen));
    }

    public static void triggerResurrection(ServerPlayer caster, String targetName) {
        MinecraftServer server = caster.level().getServer();
        if (server == null || !(caster.level() instanceof ServerLevel sl)) return;
        String clean = targetName == null ? "" : targetName.trim();
        if (clean.isEmpty()) return;

        // 1. Unban the player from the server ban list (if banned on Hardcore death!)
        UserBanList bans = server.getPlayerList().getBans();
        List<NameAndId> toUnban = new ArrayList<>();
        for (UserBanListEntry entry : bans.getEntries()) {
            NameAndId u = entry.getUser();
            if (u != null && u.name() != null && u.name().equalsIgnoreCase(clean)) {
                toUnban.add(u);
            }
        }
        for (NameAndId u : toUnban) {
            bans.remove(u);
        }
        FALLEN_NAMES.removeIf(n -> n.equalsIgnoreCase(clean));

        // 2. If near a Resurrection Machine Contraption (within 24 blocks), snap ritual dead-center into its Beacon chamber!
        Vec3 spot = null;
        synchronized (MACHINES) {
            double bestDist = 24.0 * 24.0;
            for (MachineAnchor m : MACHINES) {
                if (m.level() == sl) {
                    double d = m.center().distToCenterSqr(caster.getX(), caster.getY(), caster.getZ());
                    if (d < bestDist) {
                        bestDist = d;
                        spot = new Vec3(m.center().getX() + 0.5, m.center().getY() + 1.0, m.center().getZ() + 0.5);
                    }
                }
            }
        }
        if (spot == null) {
            Vec3 forward = caster.getLookAngle().multiply(1, 0, 1);
            if (forward.lengthSqr() < 0.01) forward = new Vec3(0, 0, 1);
            spot = caster.position().add(forward.normalize().scale(5.0));
        }

        // Queue their respawn location if they are offline (about to rejoin after unban!)
        PENDING_ON_JOIN.put(clean.toLowerCase(), new PendingRevive(sl, spot.x, spot.y, spot.z));

        // Start the 6.5-second film-style resurrection sequence!
        synchronized (ACTIVE_RITUALS) {
            ACTIVE_RITUALS.add(new ActiveRitual(sl, spot.x, spot.y, spot.z, clean));
        }

        // Opening dramatic rumble
        sl.playSound(null, caster.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.0f, 0.65f);
        sl.playSound(null, caster.blockPosition(), SoundEvents.WITHER_AMBIENT, SoundSource.HOSTILE, 0.9f, 0.6f);
    }

    public static void onPlayerJoin(ServerPlayer player) {
        PendingRevive pending = PENDING_ON_JOIN.remove(player.getGameProfile().name().toLowerCase());
        if (pending != null) {
            completeReviveOnPlayer(player, pending.level(), pending.x(), pending.y(), pending.z());
            spawnVisualLightning(pending.level(), pending.x(), pending.y(), pending.z());
        }
    }

    private static void completeReviveOnPlayer(ServerPlayer target, ServerLevel level, double x, double y, double z) {
        target.setGameMode(GameType.SURVIVAL);
        target.teleportTo(level, x, y + 0.5, z, Set.of(), target.getYRot(), 0.0f, false);
        target.setHealth(target.getMaxHealth());
        target.getFoodData().setFoodLevel(20);
        target.getFoodData().setSaturation(20.0f);
        target.removeAllEffects();
        target.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 120, 4, false, false));
        target.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 120, 2, false, false));
        target.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 60, 0, false, false));
        target.resetFallDistance();
    }

    private static void spawnVisualLightning(ServerLevel level, double x, double y, double z) {
        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level, EntitySpawnReason.COMMAND);
        if (bolt != null) {
            bolt.setPos(x, y, z);
            bolt.setVisualOnly(true); // PURE FILM CINEMA — zero fire, zero damage!
            level.addFreshEntity(bolt);
        }
    }

    public static void tickServer(MinecraftServer server) {
        idleTicks++;

        // Idle live Tesla arcs crackling continuously inside built Resurrection Contraptions!
        if (idleTicks % 6 == 0) {
            List<MachineAnchor> snap;
            synchronized (MACHINES) {
                snap = new ArrayList<>(MACHINES);
            }
            int[][] corners = {{-4, -4}, {4, -4}, {-4, 4}, {4, 4}};
            for (MachineAnchor m : snap) {
                double cx = m.center().getX() + 0.5;
                double cy = m.center().getY() + 3.5;
                double cz = m.center().getZ() + 0.5;
                int idx = (int) ((idleTicks / 6) % 4);
                double px = cx + corners[idx][0];
                double py = m.center().getY() + 6.2;
                double pz = cz + corners[idx][1];
                for (int s = 0; s <= 10; s++) {
                    double t = s / 10.0;
                    double jitter = (s > 0 && s < 10) ? (Math.random() - 0.5) * 0.35 : 0.0;
                    m.level().sendParticles(s % 2 == 0 ? GOLD_ENERGY : CRIMSON_ENERGY,
                            px + (cx - px) * t + jitter,
                            py + (cy - py) * t + jitter,
                            pz + (cz - pz) * t + jitter,
                            1, 0, 0, 0, 0);
                }
            }
        }

        List<ActiveRitual> done = new ArrayList<>();
        synchronized (ACTIVE_RITUALS) {
            for (ActiveRitual r : ACTIVE_RITUALS) {
                r.tick++;
                ServerLevel sl = r.level;
                double cx = r.x, cy = r.y, cz = r.z;

                // PHASE 1 (0..50): Glowing Ritual Ring + Rising Twin Helices
                if (r.tick <= 50) {
                    double radius = 4.2 - (r.tick / 50.0) * 0.6;
                    for (int i = 0; i < 16; i++) {
                        double a = (Math.PI * 2.0 * i / 16.0) + r.tick * 0.08;
                        sl.sendParticles(i % 2 == 0 ? GOLD_ENERGY : CRIMSON_ENERGY,
                                cx + Math.cos(a) * radius, cy + 0.25, cz + Math.sin(a) * radius, 1, 0, 0, 0, 0);
                    }
                    double h = (r.tick / 50.0) * 6.5;
                    double ha = r.tick * 0.35;
                    sl.sendParticles(ParticleTypes.END_ROD, cx + Math.cos(ha) * 1.4, cy + h, cz + Math.sin(ha) * 1.4, 2, 0.05, 0.05, 0.05, 0.01);
                    sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, cx - Math.cos(ha) * 1.4, cy + h, cz - Math.sin(ha) * 1.4, 2, 0.05, 0.05, 0.05, 0.01);
                    if (r.tick % 16 == 0) {
                        sl.playSound(null, (int) cx, (int) cy, (int) cz, SoundEvents.WARDEN_HEARTBEAT, SoundSource.HOSTILE, 1.0f, 0.6f + r.tick * 0.008f);
                    }
                }
                // PHASE 2 (51..95): Converging Tornado + 3 Perimeter Lightning Strikes!
                else if (r.tick <= 95) {
                    double frac = (r.tick - 50) / 45.0;
                    double radius = Math.max(0.4, 3.6 * (1.0 - frac));
                    for (int i = 0; i < 14; i++) {
                        double a = (Math.PI * 2.0 * i / 14.0) + r.tick * 0.28;
                        double py = cy + 0.3 + ((r.tick * 0.18 + i * 0.4) % 5.5);
                        sl.sendParticles(i % 3 == 0 ? WHITE_ENERGY : (i % 2 == 0 ? GOLD_ENERGY : CRIMSON_ENERGY),
                                cx + Math.cos(a) * radius, py, cz + Math.sin(a) * radius, 1, 0.04, 0.04, 0.04, 0.01);
                    }
                    sl.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, cx, cy + 2.0, cz, 5, 1.2, 1.6, 1.2, 0.08);
                    // 3 dramatic triangle perimeter lightning bolts!
                    if (r.tick == 56 || r.tick == 72 || r.tick == 86) {
                        double la = (r.tick == 56 ? 0.0 : (r.tick == 72 ? 2.094 : 4.188));
                        spawnVisualLightning(sl, cx + Math.cos(la) * 3.8, cy, cz + Math.sin(la) * 3.8);
                        sl.playSound(null, (int) cx, (int) cy, (int) cz, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.WEATHER, 1.0f, 0.85f);
                    }
                }
                // PHASE 3 (tick 96): THE GRAND RESURRECTION CLIMAX!!
                else if (r.tick == 96) {
                    // Triple center visual lightning strike!
                    spawnVisualLightning(sl, cx, cy, cz);
                    spawnVisualLightning(sl, cx + 0.4, cy, cz - 0.4);
                    spawnVisualLightning(sl, cx - 0.4, cy, cz + 0.4);

                    // Massive golden-white-crimson shockwave burst!
                    sl.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, cx, cy + 1.5, cz, 120, 1.5, 2.2, 1.5, 0.45);
                    sl.sendParticles(ParticleTypes.END_ROD, cx, cy + 2.0, cz, 70, 2.0, 2.8, 2.0, 0.2);
                    sl.sendParticles(ParticleTypes.EXPLOSION_EMITTER, cx, cy + 1.2, cz, 2, 0.5, 0.5, 0.5, 0.0);
                    sl.sendParticles(GOLD_ENERGY, cx, cy + 1.0, cz, 80, 2.4, 1.4, 2.4, 0.1);

                    // Overdramatic film audio combo!
                    sl.playSound(null, (int) cx, (int) cy, (int) cz, SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 1.0f, 0.8f);
                    sl.playSound(null, (int) cx, (int) cy, (int) cz, SoundEvents.ENDER_DRAGON_GROWL, SoundSource.HOSTILE, 0.85f, 0.7f);
                    sl.playSound(null, (int) cx, (int) cy, (int) cz, SoundEvents.TRIDENT_THUNDER.value(), SoundSource.WEATHER, 1.0f, 0.85f);

                    // If the target player is currently online (e.g. Hardcore Spectator), revive them RIGHT NOW!
                    ServerPlayer onlineTarget = server.getPlayerList().getPlayerByName(r.targetName);
                    if (onlineTarget != null) {
                        PENDING_ON_JOIN.remove(r.targetName.toLowerCase());
                        completeReviveOnPlayer(onlineTarget, sl, cx, cy, cz);
                    }

                    // Cinematic title reveal for everyone on the server!
                    ClientboundSetTitleTextPacket title = new ClientboundSetTitleTextPacket(Component.literal("§6✦ " + r.targetName.toUpperCase() + " ✦"));
                    ClientboundSetSubtitleTextPacket sub = new ClientboundSetSubtitleTextPacket(Component.literal("§cRETURNED FROM THE DEAD"));
                    for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
                        sp.connection.send(title);
                        sp.connection.send(sub);
                    }
                }
                // Lingering golden ember fallout (97..130)
                else if (r.tick <= 130) {
                    if (r.tick % 2 == 0) {
                        sl.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, cx, cy + 1.5, cz, 6, 1.8, 1.8, 1.8, 0.05);
                        sl.sendParticles(ParticleTypes.END_ROD, cx, cy + 1.2, cz, 3, 1.6, 1.5, 1.6, 0.03);
                    }
                } else {
                    done.add(r);
                }
            }
            ACTIVE_RITUALS.removeAll(done);
        }
    }
}
