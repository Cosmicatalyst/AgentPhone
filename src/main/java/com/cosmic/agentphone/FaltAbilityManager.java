package com.cosmic.agentphone;

import com.cosmic.agentphone.net.MourningPayloads;
import com.cosmic.agentphone.net.PhonePayloads;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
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
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Falltolizer's 4 Keybind Superpowers for Mourning Call:
 *  1. [Z] Telekinesis Grab: Lift & move players/mobs with mouse cursor (black particles on victim, red on Falt)
 *  2. [X] Crimson Energy Beam: Blasts glowing red plasma beam hurting enemies
 *  3. [C] Crimson Forcefield Shield: Glowing 3D red dome blocking damage & repelling threats
 *  4. [R] Consuming Darkness Freeze: Locks target completely in place inside a vortex of black darkness
 */
public final class FaltAbilityManager {
    private FaltAbilityManager() {}

    private static final DustParticleOptions RED_AURA    = new DustParticleOptions(0xFF1A1A, 1.45f);
    private static final DustParticleOptions RED_BEAM    = new DustParticleOptions(0xFF1020, 1.85f);
    private static final DustParticleOptions RED_CORE    = new DustParticleOptions(0xFF8A8A, 1.05f);
    private static final DustParticleOptions RED_SHIELD  = new DustParticleOptions(0xDC2626, 1.35f);
    private static final DustParticleOptions BLACK_VOID  = new DustParticleOptions(0x07070A, 1.95f);
    private static final DustParticleOptions DARK_VEIN   = new DustParticleOptions(0x991B1B, 1.25f);

    public record GrabState(ServerLevel level, UUID targetUuid, String targetName, double distance) {}
    public record FreezeState(ServerLevel level, double x, double y, double z, int ticksLeft) {}

    private static final Set<UUID> GRANTED_PLAYERS = ConcurrentHashMap.newKeySet();
    private static final Map<UUID, GrabState> ACTIVE_GRABS = new ConcurrentHashMap<>();
    private static final Set<UUID> ACTIVE_SHIELDS = ConcurrentHashMap.newKeySet();
    private static final Map<UUID, FreezeState> FROZEN_ENTITIES = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> BEAM_COOLDOWN = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> FREEZE_COOLDOWN = new ConcurrentHashMap<>();
    private static long ticks = 0L;

    public static void onPlayerJoin(ServerPlayer player) {
        String name = player.getGameProfile().name().toLowerCase();
        if (name.contains("falt")) {
            GRANTED_PLAYERS.add(player.getUUID());
        }
        syncState(player);
    }

    public static void onPlayerDisconnect(ServerPlayer player) {
        ACTIVE_GRABS.remove(player.getUUID());
        ACTIVE_SHIELDS.remove(player.getUUID());
        FROZEN_ENTITIES.remove(player.getUUID());
    }

    public static boolean hasPowers(ServerPlayer player) {
        return GRANTED_PLAYERS.contains(player.getUUID())
                || player.getGameProfile().name().toLowerCase().contains("falt");
    }

    public static void grantPowers(ServerPlayer player) {
        GRANTED_PLAYERS.add(player.getUUID());
        syncState(player);
        ServerPlayNetworking.send(player, new PhonePayloads.HackResultS2C(
                true, "MOURNING CALL POWERS AWAKENED", "[Z] Grab · [X] Beam · [C] Shield · [R] Darkness Freeze"
        ));
    }

    public static void revokePowers(ServerPlayer player) {
        GRANTED_PLAYERS.remove(player.getUUID());
        ACTIVE_GRABS.remove(player.getUUID());
        ACTIVE_SHIELDS.remove(player.getUUID());
        syncState(player);
    }

    public static void syncState(ServerPlayer player) {
        GrabState grab = ACTIVE_GRABS.get(player.getUUID());
        FreezeState frz = FROZEN_ENTITIES.get(player.getUUID());
        ServerPlayNetworking.send(player, new MourningPayloads.MourningStateS2C(
                hasPowers(player),
                grab != null,
                grab != null ? grab.targetName() : "",
                ACTIVE_SHIELDS.contains(player.getUUID()),
                frz != null ? frz.ticksLeft() : 0,
                ZiplineManager.isRiding(player.getUUID())
        ));
    }

    public static void handleAbility(ServerPlayer player, String ability) {
        if ("ZIP_DISMOUNT".equals(ability)) {
            ZiplineManager.dismount(player);
            return;
        }
        if (!hasPowers(player)) {
            player.displayClientMessage(Component.literal("§c[Mourning Call] Only Falltolizer has these abilities! (Use /falt grant @s to unlock)"), true);
            return;
        }
        switch (ability) {
            case "GRAB" -> toggleTelekinesisGrab(player);
            case "BEAM" -> fireCrimsonBeam(player);
            case "SHIELD" -> toggleRedShield(player);
            case "FREEZE" -> castDarknessFreeze(player);
            default -> {}
        }
    }

    // -----------------------------------------------------------------------
    // ABILITY 1: TELEKINESIS GRAB ([Z]) — Lift & move players with mouse cursor!
    // -----------------------------------------------------------------------
    private static void toggleTelekinesisGrab(ServerPlayer caster) {
        GrabState existing = ACTIVE_GRABS.remove(caster.getUUID());
        if (existing != null) {
            // Release with a slight directional throw along current look vector!
            Entity target = existing.level().getEntity(existing.targetUuid());
            if (target != null) {
                Vec3 throwVec = caster.getLookAngle().scale(0.65).add(0, 0.25, 0);
                target.setDeltaMovement(throwVec);
                target.hurtMarked = true;
                target.resetFallDistance();
            }
            caster.level().playSound(null, caster.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 0.65f, 1.3f);
            syncState(caster);
            return;
        }

        LivingEntity target = findLookTarget(caster, 24.0);
        if (target == null) {
            caster.displayClientMessage(Component.literal("§c[Telekinesis] Aim at a player or entity within 24 blocks!"), true);
            return;
        }
        double dist = Math.max(4.5, Math.min(14.0, caster.distanceTo(target)));
        String name = target instanceof ServerPlayer sp ? sp.getGameProfile().name() : target.getName().getString();
        ACTIVE_GRABS.put(caster.getUUID(), new GrabState((ServerLevel) caster.level(), target.getUUID(), name, dist));
        caster.level().playSound(null, caster.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.7f, 0.75f);
        if (target instanceof ServerPlayer sp) {
            ServerPlayNetworking.send(sp, new PhonePayloads.HackResultS2C(false, "TELEKINETIC GRIP!", caster.getGameProfile().name() + " has seized control of your movement!"));
        }
        syncState(caster);
    }

    // -----------------------------------------------------------------------
    // ABILITY 2: CRIMSON ENERGY BEAM ([X]) — Blasts glowing red beams!
    // -----------------------------------------------------------------------
    private static void fireCrimsonBeam(ServerPlayer caster) {
        if (!(caster.level() instanceof ServerLevel sl)) return;
        long now = System.currentTimeMillis();
        long last = BEAM_COOLDOWN.getOrDefault(caster.getUUID(), 0L);
        if (now - last < 1800L) return;
        BEAM_COOLDOWN.put(caster.getUUID(), now);

        Vec3 start = caster.getEyePosition().add(0, -0.22, 0);
        Vec3 dir = caster.getLookAngle().normalize();

        sl.playSound(null, caster.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 0.65f, 1.45f);
        sl.playSound(null, caster.blockPosition(), SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 0.9f, 0.7f);

        Set<UUID> hitAlready = ConcurrentHashMap.newKeySet();
        Vec3 endPoint = start.add(dir.scale(32.0));

        for (double step = 0.8; step <= 32.0; step += 0.5) {
            Vec3 p = start.add(dir.scale(step));
            BlockPos bp = BlockPos.containing(p);
            if (!sl.getBlockState(bp).isAir() && sl.getBlockState(bp).isSolid()) {
                endPoint = p;
                break;
            }
            // Dense glowing red beam core + outer plasma halo
            sl.sendParticles(RED_BEAM, p.x, p.y, p.z, 3, 0.08, 0.08, 0.08, 0.01);
            sl.sendParticles(RED_CORE, p.x, p.y, p.z, 1, 0.03, 0.03, 0.03, 0.0);
            if (((int) (step * 2)) % 3 == 0) {
                sl.sendParticles(ParticleTypes.FLAME, p.x, p.y, p.z, 1, 0.06, 0.06, 0.06, 0.01);
            }

            AABB box = new AABB(p.x - 0.85, p.y - 0.85, p.z - 0.85, p.x + 0.85, p.y + 0.85, p.z + 0.85);
            for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, box, ent -> ent != caster && ent.isAlive())) {
                if (hitAlready.add(e.getUUID())) {
                    e.hurtServer(sl, sl.damageSources().magic(), 8.0f);
                    e.setDeltaMovement(dir.x * 0.9, 0.35, dir.z * 0.9);
                    e.hurtMarked = true;
                    sl.sendParticles(RED_BEAM, e.getX(), e.getY() + 1.0, e.getZ(), 20, 0.45, 0.5, 0.45, 0.08);
                    sl.sendParticles(ParticleTypes.FLAME, e.getX(), e.getY() + 1.0, e.getZ(), 10, 0.35, 0.4, 0.35, 0.06);
                }
            }
        }
        // Impact flare at beam end
        sl.sendParticles(RED_BEAM, endPoint.x, endPoint.y, endPoint.z, 24, 0.4, 0.4, 0.4, 0.08);
        sl.sendParticles(ParticleTypes.CRIMSON_SPORE, endPoint.x, endPoint.y, endPoint.z, 16, 0.5, 0.5, 0.5, 0.04);
    }

    // -----------------------------------------------------------------------
    // ABILITY 3: RED FORCEFIELD SHIELD ([C]) — Glowing red defensive dome!
    // -----------------------------------------------------------------------
    private static void toggleRedShield(ServerPlayer caster) {
        if (ACTIVE_SHIELDS.remove(caster.getUUID())) {
            caster.level().playSound(null, caster.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 0.7f, 1.1f);
        } else {
            ACTIVE_SHIELDS.add(caster.getUUID());
            caster.level().playSound(null, caster.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.75f, 0.9f);
        }
        syncState(caster);
    }

    public static boolean allowDamage(LivingEntity entity, DamageSource source, float amount) {
        if (entity instanceof ServerPlayer sp && ACTIVE_SHIELDS.contains(sp.getUUID())) {
            // Let /kill or void pass, block everything else with red shield deflection!
            if (source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
                return true;
            }
            if (sp.level() instanceof ServerLevel sl) {
                sl.playSound(null, sp.blockPosition(), SoundEvents.SHIELD_BLOCK.value(), SoundSource.PLAYERS, 0.9f, 1.35f);
                sl.sendParticles(RED_BEAM, sp.getX(), sp.getY() + 1.0, sp.getZ(), 26, 0.9, 0.9, 0.9, 0.05);
            }
            return false;
        }
        return true;
    }

    // -----------------------------------------------------------------------
    // ABILITY 4: CONSUMING DARKNESS FREEZE ([R]) — Darkness consumes & freezes!
    // -----------------------------------------------------------------------
    private static void castDarknessFreeze(ServerPlayer caster) {
        if (!(caster.level() instanceof ServerLevel sl)) return;
        long now = System.currentTimeMillis();
        long last = FREEZE_COOLDOWN.getOrDefault(caster.getUUID(), 0L);
        if (now - last < 5000L) {
            long rem = (5000L - (now - last)) / 1000L + 1;
            caster.displayClientMessage(Component.literal("§8[Darkness Freeze] Recharging (" + rem + "s)"), true);
            return;
        }

        List<LivingEntity> targets = new ArrayList<>();
        LivingEntity aimed = findLookTarget(caster, 26.0);
        if (aimed != null) {
            targets.add(aimed);
        } else {
            // Shockwave freeze all nearby enemies within 11 blocks!
            AABB area = caster.getBoundingBox().inflate(11.0);
            targets.addAll(sl.getEntitiesOfClass(LivingEntity.class, area, e -> e != caster && e.isAlive()));
        }
        if (targets.isEmpty()) {
            caster.displayClientMessage(Component.literal("§8[Darkness Freeze] No targets in sight or within 11 blocks!"), true);
            return;
        }

        FREEZE_COOLDOWN.put(caster.getUUID(), now);
        sl.playSound(null, caster.blockPosition(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 1.0f, 0.7f);
        sl.sendParticles(RED_AURA, caster.getX(), caster.getY() + 1.0, caster.getZ(), 22, 0.5, 0.7, 0.5, 0.05);

        for (LivingEntity t : targets) {
            FROZEN_ENTITIES.put(t.getUUID(), new FreezeState(sl, t.getX(), t.getY(), t.getZ(), 110)); // 5.5 seconds!
            t.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 125, 0, false, false));
            t.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 115, 0, false, false));
            t.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 115, 127, false, false));
            t.setDeltaMovement(Vec3.ZERO);
            t.hurtMarked = true;
            sl.playSound(null, t.blockPosition(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.HOSTILE, 1.0f, 0.65f);
            sl.sendParticles(BLACK_VOID, t.getX(), t.getY() + 1.0, t.getZ(), 40, 0.6, 0.9, 0.6, 0.04);
            if (t instanceof ServerPlayer sp) {
                syncState(sp);
            }
        }
    }

    // -----------------------------------------------------------------------
    // SERVER TICK: Drive Telekinesis, Red Forcefield Dome, & Consuming Darkness!
    // -----------------------------------------------------------------------
    public static void tickServer(MinecraftServer server) {
        ticks++;

        // 1. Active Telekinesis Grabs (Complete movement control via mouse cursor!)
        if (!ACTIVE_GRABS.isEmpty()) {
            List<UUID> ended = new ArrayList<>();
            for (Map.Entry<UUID, GrabState> entry : ACTIVE_GRABS.entrySet()) {
                ServerPlayer caster = server.getPlayerList().getPlayer(entry.getKey());
                GrabState g = entry.getValue();
                if (caster == null || !caster.isAlive()) {
                    ended.add(entry.getKey());
                    continue;
                }
                Entity target = g.level().getEntity(g.targetUuid());
                if (target == null || !target.isAlive() || target.level() != caster.level()) {
                    ended.add(entry.getKey());
                    syncState(caster);
                    continue;
                }
                Vec3 dest = caster.getEyePosition().add(caster.getLookAngle().scale(g.distance()));
                // Keep slightly above solid floor
                target.resetFallDistance();
                target.setDeltaMovement(Vec3.ZERO);
                if (target instanceof ServerPlayer victim) {
                    victim.teleportTo((ServerLevel) caster.level(), dest.x, dest.y - 0.8, dest.z, Set.of(), victim.getYRot(), victim.getXRot(), false);
                } else {
                    target.setPos(dest.x, dest.y - 0.8, dest.z);
                    target.hurtMarked = true;
                }

                // Victim: swirling BLACK shadow particles!
                ServerLevel sl = (ServerLevel) caster.level();
                double angle = ticks * 0.45;
                for (int k = 0; k < 2; k++) {
                    double a = angle + k * Math.PI;
                    double px = target.getX() + Math.cos(a) * 0.75;
                    double pz = target.getZ() + Math.sin(a) * 0.75;
                    double py = target.getY() + 0.3 + ((ticks * 0.08 + k * 0.7) % 1.5);
                    sl.sendParticles(BLACK_VOID, px, py, pz, 2, 0.06, 0.06, 0.06, 0.01);
                }
                if (ticks % 2 == 0) {
                    sl.sendParticles(ParticleTypes.SQUID_INK, target.getX(), target.getY() + 0.9, target.getZ(), 2, 0.35, 0.45, 0.35, 0.01);
                    sl.sendParticles(ParticleTypes.SMOKE, target.getX(), target.getY() + 0.8, target.getZ(), 2, 0.3, 0.4, 0.3, 0.01);
                }

                // Falltolizer: swirling RED crimson energy particles!
                double fa = -ticks * 0.35;
                sl.sendParticles(RED_AURA, caster.getX() + Math.cos(fa) * 0.85, caster.getY() + 1.0, caster.getZ() + Math.sin(fa) * 0.85, 2, 0.08, 0.15, 0.08, 0.01);
                sl.sendParticles(RED_AURA, caster.getX() - Math.cos(fa) * 0.85, caster.getY() + 1.2, caster.getZ() - Math.sin(fa) * 0.85, 2, 0.08, 0.15, 0.08, 0.01);
                if (ticks % 3 == 0) {
                    sl.sendParticles(ParticleTypes.CRIMSON_SPORE, caster.getX(), caster.getY() + 1.0, caster.getZ(), 4, 0.45, 0.55, 0.45, 0.02);
                }
            }
            for (UUID id : ended) ACTIVE_GRABS.remove(id);
        }

        // 2. Glowing 3D Red Forcefield Shields!
        if (!ACTIVE_SHIELDS.isEmpty()) {
            List<UUID> drop = new ArrayList<>();
            for (UUID uid : ACTIVE_SHIELDS) {
                ServerPlayer caster = server.getPlayerList().getPlayer(uid);
                if (caster == null || !caster.isAlive()) {
                    drop.add(uid);
                    continue;
                }
                ServerLevel sl = (ServerLevel) caster.level();
                double r = 2.15;
                double cx = caster.getX();
                double cy = caster.getY() + 1.05;
                double cz = caster.getZ();

                // Draw glowing 3D spherical red energy lattice every 2 ticks
                if (ticks % 2 == 0) {
                    double rot = ticks * 0.14;
                    for (int i = 0; i < 12; i++) {
                        double theta = (Math.PI * 2.0 * i / 12.0) + rot;
                        // Equator ring
                        sl.sendParticles(RED_SHIELD, cx + Math.cos(theta) * r, cy, cz + Math.sin(theta) * r, 1, 0, 0, 0, 0);
                        // Tilted vertical rings for full glowing sphere dome!
                        double vr = r * 0.92;
                        sl.sendParticles(RED_SHIELD, cx + Math.cos(theta) * vr, cy + Math.sin(theta) * vr * 0.85, cz + Math.sin(rot) * Math.cos(theta) * 0.4, 1, 0, 0, 0, 0);
                        sl.sendParticles(RED_SHIELD, cx + Math.cos(rot) * Math.cos(theta) * 0.4, cy + Math.sin(theta) * vr * 0.85, cz + Math.cos(theta) * vr, 1, 0, 0, 0, 0);
                    }
                }

                // Repel enemies & projectiles approaching the forcefield!
                AABB dome = caster.getBoundingBox().inflate(2.5);
                for (Entity e : sl.getEntities(caster, dome)) {
                    if (e instanceof LivingEntity || e instanceof Projectile) {
                        Vec3 push = e.position().subtract(caster.position());
                        double len = Math.max(0.1, push.horizontalDistance());
                        e.setDeltaMovement(push.x / len * 0.75, 0.25, push.z / len * 0.75);
                        e.hurtMarked = true;
                        if (ticks % 6 == 0) {
                            sl.sendParticles(RED_BEAM, e.getX(), e.getY() + 0.8, e.getZ(), 6, 0.2, 0.2, 0.2, 0.04);
                        }
                    }
                }
            }
            for (UUID uid : drop) ACTIVE_SHIELDS.remove(uid);
        }

        // 3. Consuming Darkness Freeze Vortex!
        if (!FROZEN_ENTITIES.isEmpty()) {
            List<UUID> thawed = new ArrayList<>();
            for (Map.Entry<UUID, FreezeState> entry : FROZEN_ENTITIES.entrySet()) {
                FreezeState st = entry.getValue();
                Entity ent = st.level().getEntity(entry.getKey());
                int next = st.ticksLeft() - 1;
                if (ent == null || !ent.isAlive() || next <= 0) {
                    thawed.add(entry.getKey());
                    if (ent instanceof ServerPlayer sp) {
                        ServerPlayNetworking.send(sp, new MourningPayloads.MourningStateS2C(
                                hasPowers(sp), ACTIVE_GRABS.containsKey(sp.getUUID()), "",
                                ACTIVE_SHIELDS.contains(sp.getUUID()), 0, ZiplineManager.isRiding(sp.getUUID())
                        ));
                    }
                    continue;
                }
                FROZEN_ENTITIES.put(entry.getKey(), new FreezeState(st.level(), st.x(), st.y(), st.z(), next));

                // Hard-lock victim in place!
                ent.setDeltaMovement(Vec3.ZERO);
                ent.resetFallDistance();
                if (ent instanceof ServerPlayer sp) {
                    sp.teleportTo(st.level(), st.x(), st.y(), st.z(), Set.of(), sp.getYRot(), sp.getXRot(), false);
                    if (next % 10 == 0) syncState(sp);
                } else {
                    ent.setPos(st.x(), st.y(), st.z());
                    ent.hurtMarked = true;
                }

                // Rising consuming vortex of black darkness + crimson veins!
                ServerLevel sl = st.level();
                double spin = ticks * 0.38;
                for (int k = 0; k < 3; k++) {
                    double a = spin + k * (Math.PI * 2.0 / 3.0);
                    double radius = 0.65 + 0.25 * Math.sin(ticks * 0.15 + k);
                    double py = st.y() + ((ticks * 0.1 + k * 0.65) % 2.1);
                    sl.sendParticles(BLACK_VOID, st.x() + Math.cos(a) * radius, py, st.z() + Math.sin(a) * radius, 2, 0.08, 0.08, 0.08, 0.01);
                }
                if (ticks % 2 == 0) {
                    sl.sendParticles(ParticleTypes.SQUID_INK, st.x(), st.y() + 1.0, st.z(), 3, 0.4, 0.6, 0.4, 0.02);
                    sl.sendParticles(DARK_VEIN, st.x(), st.y() + 1.1, st.z(), 2, 0.45, 0.55, 0.45, 0.01);
                }
                if (ticks % 10 == 0) {
                    sl.sendParticles(ParticleTypes.SCULK_SOUL, st.x(), st.y() + 0.3, st.z(), 2, 0.35, 0.2, 0.35, 0.04);
                }
                if (ticks % 22 == 0) {
                    sl.playSound(null, ent.blockPosition(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.HOSTILE, 0.85f, 0.6f);
                }
            }
            for (UUID uid : thawed) FROZEN_ENTITIES.remove(uid);
        }
    }

    private static LivingEntity findLookTarget(ServerPlayer caster, double range) {
        Vec3 eye = caster.getEyePosition();
        Vec3 look = caster.getLookAngle().normalize();
        AABB search = caster.getBoundingBox().expandTowards(look.scale(range)).inflate(2.5);
        LivingEntity best = null;
        double bestScore = Double.MAX_VALUE;

        for (LivingEntity e : caster.level().getEntitiesOfClass(LivingEntity.class, search, ent -> ent != caster && ent.isAlive())) {
            Vec3 toEnt = e.getBoundingBox().getCenter().subtract(eye);
            double dist = toEnt.length();
            if (dist > range || dist < 0.5) continue;
            double dot = toEnt.normalize().dot(look);
            if (dot < 0.88) continue; // ~28 deg forgiving aim cone
            // Prioritize players slightly over mobs
            double score = dist * (1.0 - dot + 0.05) * (e instanceof ServerPlayer ? 0.65 : 1.0);
            if (score < bestScore) {
                bestScore = score;
                best = e;
            }
        }
        return best;
    }
}
