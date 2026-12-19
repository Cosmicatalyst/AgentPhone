package com.cosmic.agentphone;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Secret Agent Gear & The Resurrection Vector (Basketball!) for Mourning Call:
 *  - ResurrectionVectorItem: Opens Hardcore Fallen/Banned Player Resurrection GUI
 *  - SilencedPistolItem: Whisper-quiet Hitman suppressed pistol (36m range, smoke tracer, 7 dmg)
 *  - SmokeGrenadeItem: Deploys a dense 6-second tactical smoke screen cloud
 *  - GrapplingHookItem: Fires a 38m steel grapple line pulling the agent smoothly onto rooftops
 */
public final class AgentGearItems {
    private AgentGearItems() {}

    public record SmokeCloud(ServerLevel level, double x, double y, double z, int ticksLeft) {}
    public record ActiveBall(ServerLevel level, UUID entityId, double lastVy, int bouncesLeft) {}
    private static final List<SmokeCloud> SMOKE_CLOUDS = new ArrayList<>();
    private static final Map<UUID, ActiveBall> BOUNCING_BALLS = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> GRAPPLE_NO_FALL = new ConcurrentHashMap<>();

    public static boolean hasGrappleFallImmunity(UUID uuid) {
        return System.currentTimeMillis() < GRAPPLE_NO_FALL.getOrDefault(uuid, 0L);
    }

    public static void tickServer(MinecraftServer server) {
        // 1. Elastic Bouncing Basketballs!
        if (!BOUNCING_BALLS.isEmpty()) {
            List<UUID> done = new ArrayList<>();
            for (Map.Entry<UUID, ActiveBall> entry : BOUNCING_BALLS.entrySet()) {
                ActiveBall ab = entry.getValue();
                Entity ent = ab.level().getEntity(ab.entityId());
                if (!(ent instanceof ItemEntity ball) || !ball.isAlive() || ab.bouncesLeft() <= 0) {
                    done.add(entry.getKey());
                    continue;
                }
                Vec3 vel = ball.getDeltaMovement();
                if (ball.onGround() && ab.lastVy() < -0.14) {
                    double reboundY = Math.min(0.68, Math.abs(ab.lastVy()) * 0.74);
                    ball.setDeltaMovement(vel.x * 0.88, reboundY, vel.z * 0.88);
                    ball.hurtMarked = true;
                    ab.level().playSound(null, ball.blockPosition(), SoundEvents.NOTE_BLOCK_BASEDRUM.value(), SoundSource.PLAYERS, 0.75f, 0.85f + (float) (reboundY * 0.4));
                    BOUNCING_BALLS.put(entry.getKey(), new ActiveBall(ab.level(), ab.entityId(), reboundY, ab.bouncesLeft() - 1));
                } else {
                    BOUNCING_BALLS.put(entry.getKey(), new ActiveBall(ab.level(), ab.entityId(), vel.y, ab.bouncesLeft()));
                }
            }
            for (UUID id : done) BOUNCING_BALLS.remove(id);
        }

        // 2. Tactical Smoke Grenade Clouds
        synchronized (SMOKE_CLOUDS) {
            if (SMOKE_CLOUDS.isEmpty()) return;
            List<SmokeCloud> next = new ArrayList<>();
            for (SmokeCloud sc : SMOKE_CLOUDS) {
                int rem = sc.ticksLeft() - 1;
                if (rem <= 0) continue;
                next.add(new SmokeCloud(sc.level(), sc.x(), sc.y(), sc.z(), rem));
                if (rem % 2 == 0) {
                    sc.level().sendParticles(ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, sc.x(), sc.y() + 0.8, sc.z(), 8, 2.4, 1.3, 2.4, 0.01);
                    sc.level().sendParticles(ParticleTypes.LARGE_SMOKE, sc.x(), sc.y() + 1.0, sc.z(), 12, 2.6, 1.4, 2.6, 0.02);
                }
                if (rem % 10 == 0) {
                    AABB box = new AABB(sc.x() - 4.2, sc.y() - 1.5, sc.z() - 4.2, sc.x() + 4.2, sc.y() + 3.5, sc.z() + 4.2);
                    for (LivingEntity e : sc.level().getEntitiesOfClass(LivingEntity.class, box)) {
                        e.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 32, 0, false, false));
                    }
                }
            }
            SMOKE_CLOUDS.clear();
            SMOKE_CLOUDS.addAll(next);
        }
    }

    // 1. RESURRECTION VECTOR (Portable Sci-Fi Core)
    public static class ResurrectionVectorItem extends Item {
        public ResurrectionVectorItem(Properties properties) {
            super(properties);
        }

        @Override
        public InteractionResult use(Level level, Player player, InteractionHand hand) {
            if (!level.isClientSide() && player instanceof ServerPlayer sp) {
                ResurrectionManager.openGuiFor(sp);
            }
            return InteractionResult.SUCCESS;
        }
    }

    // 1B. REAL PLAYABLE BOUNCING BASKETBALL! (Right-Click to Shoot/Pass, Shift+Right-Click to Dribble!)
    public static class BasketballItem extends Item {
        public BasketballItem(Properties properties) {
            super(properties);
        }

        @Override
        public InteractionResult use(Level level, Player player, InteractionHand hand) {
            if (!level.isClientSide() && level instanceof ServerLevel sl && player instanceof ServerPlayer sp) {
                Vec3 eye = sp.getEyePosition();
                Vec3 dir = sp.getLookAngle().normalize();
                ItemStack ballStack = new ItemStack(AgentPhoneMod.BASKETBALL, 1);
                ItemEntity ball = new ItemEntity(sl, eye.x + dir.x * 0.7, eye.y - 0.15, eye.z + dir.z * 0.7, ballStack);
                if (sp.isShiftKeyDown()) {
                    // Dribble straight down in front of player!
                    ball.setDeltaMovement(dir.x * 0.35, -0.55, dir.z * 0.35);
                    ball.setPickUpDelay(10);
                } else {
                    // Full jump-shot / pass arc!
                    ball.setDeltaMovement(dir.x * 1.05, Math.max(0.28, dir.y * 0.95 + 0.32), dir.z * 1.05);
                    ball.setPickUpDelay(16);
                }
                sl.addFreshEntity(ball);
                BOUNCING_BALLS.put(ball.getUUID(), new ActiveBall(sl, ball.getUUID(), ball.getDeltaMovement().y, 6));
                sl.playSound(null, sp.blockPosition(), SoundEvents.NOTE_BLOCK_BASEDRUM.value(), SoundSource.PLAYERS, 0.75f, 1.15f);
                if (!sp.isCreative()) {
                    sp.getItemInHand(hand).shrink(1);
                }
            }
            return InteractionResult.SUCCESS;
        }
    }

    // 2. SILENCED TACTICAL PISTOL (Agent 47 Suppressed Sidearm)
    public static class SilencedPistolItem extends Item {
        private static final DustParticleOptions TRACER = new DustParticleOptions(0xCBD5E1, 0.45f);
        private static final Map<UUID, Long> FIRE_CD = new ConcurrentHashMap<>();

        public SilencedPistolItem(Properties properties) {
            super(properties);
        }

        @Override
        public InteractionResult use(Level level, Player player, InteractionHand hand) {
            if (!level.isClientSide() && level instanceof ServerLevel sl && player instanceof ServerPlayer sp) {
                long now = System.currentTimeMillis();
                if (now - FIRE_CD.getOrDefault(sp.getUUID(), 0L) < 280L) return InteractionResult.PASS;
                FIRE_CD.put(sp.getUUID(), now);

                // Whisper-quiet suppressed "pffft!" sound
                sl.playSound(null, sp.blockPosition(), SoundEvents.CROSSBOW_SHOOT, SoundSource.PLAYERS, 0.35f, 2.0f);
                Vec3 start = sp.getEyePosition().add(0, -0.1, 0);
                Vec3 dir = sp.getLookAngle().normalize();

                for (double d = 1.0; d <= 36.0; d += 0.65) {
                    Vec3 p = start.add(dir.scale(d));
                    BlockPos bp = BlockPos.containing(p);
                    if (!sl.getBlockState(bp).isAir() && sl.getBlockState(bp).isSolid()) {
                        sl.sendParticles(ParticleTypes.SMOKE, p.x, p.y, p.z, 5, 0.08, 0.08, 0.08, 0.02);
                        break;
                    }
                    if (((int) (d * 2)) % 2 == 0) {
                        sl.sendParticles(TRACER, p.x, p.y, p.z, 1, 0, 0, 0, 0);
                    }
                    AABB hitBox = new AABB(p.x - 0.45, p.y - 0.45, p.z - 0.45, p.x + 0.45, p.y + 0.45, p.z + 0.45);
                    List<LivingEntity> hits = sl.getEntitiesOfClass(LivingEntity.class, hitBox, e -> e != sp && e.isAlive());
                    if (!hits.isEmpty()) {
                        LivingEntity target = hits.get(0);
                        target.hurtServer(sl, sl.damageSources().playerAttack(sp), 7.0f);
                        sl.sendParticles(ParticleTypes.CRIT, p.x, p.y, p.z, 10, 0.2, 0.2, 0.2, 0.08);
                        break;
                    }
                }
            }
            return InteractionResult.SUCCESS;
        }
    }

    // 3. TACTICAL SMOKE GRENADE
    public static class SmokeGrenadeItem extends Item {
        public SmokeGrenadeItem(Properties properties) {
            super(properties);
        }

        @Override
        public InteractionResult use(Level level, Player player, InteractionHand hand) {
            if (!level.isClientSide() && level instanceof ServerLevel sl && player instanceof ServerPlayer sp) {
                Vec3 start = sp.getEyePosition();
                Vec3 dir = sp.getLookAngle().normalize();
                Vec3 spot = start.add(dir.scale(7.0));
                for (double d = 1.0; d <= 14.0; d += 0.7) {
                    Vec3 p = start.add(dir.scale(d));
                    if (!sl.getBlockState(BlockPos.containing(p)).isAir()) {
                        spot = p.subtract(dir.scale(0.8));
                        break;
                    }
                    spot = p;
                }
                synchronized (SMOKE_CLOUDS) {
                    SMOKE_CLOUDS.add(new SmokeCloud(sl, spot.x, spot.y, spot.z, 130)); // 6.5s thick tactical smoke!
                }
                sl.playSound(null, BlockPos.containing(spot), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.8f, 0.75f);
                if (!sp.isCreative()) {
                    sp.getItemInHand(hand).shrink(1);
                }
            }
            return InteractionResult.SUCCESS;
        }
    }

    // 4. TACTICAL GRAPPLING HOOK
    public static class GrapplingHookItem extends Item {
        private static final DustParticleOptions CABLE = new DustParticleOptions(0x38BDF8, 0.65f);

        public GrapplingHookItem(Properties properties) {
            super(properties);
        }

        @Override
        public InteractionResult use(Level level, Player player, InteractionHand hand) {
            if (!level.isClientSide() && level instanceof ServerLevel sl && player instanceof ServerPlayer sp) {
                Vec3 start = sp.getEyePosition();
                Vec3 dir = sp.getLookAngle().normalize();
                Vec3 anchor = null;
                for (double d = 2.0; d <= 38.0; d += 0.6) {
                    Vec3 p = start.add(dir.scale(d));
                    BlockPos bp = BlockPos.containing(p);
                    if (!sl.getBlockState(bp).isAir() && sl.getBlockState(bp).isSolid()) {
                        anchor = p;
                        break;
                    }
                }
                if (anchor == null) return InteractionResult.PASS;

                // Draw instant steel grapple cable
                double len = start.distanceTo(anchor);
                int steps = Math.min(60, Math.max(6, (int) (len * 1.5)));
                for (int i = 0; i <= steps; i++) {
                    double t = (double) i / steps;
                    sl.sendParticles(CABLE,
                            start.x + (anchor.x - start.x) * t,
                            start.y + (anchor.y - start.y) * t,
                            start.z + (anchor.z - start.z) * t,
                            1, 0, 0, 0, 0);
                }

                // Launch agent smoothly toward anchor with zero fall damage!
                Vec3 pull = anchor.subtract(sp.position()).normalize();
                double boost = Math.min(2.35, Math.max(1.25, len * 0.085));
                sp.setDeltaMovement(pull.x * boost, Math.max(0.55, pull.y * boost + 0.35), pull.z * boost);
                sp.hurtMarked = true;
                sp.resetFallDistance();
                GRAPPLE_NO_FALL.put(sp.getUUID(), System.currentTimeMillis() + 4500L);
                sl.playSound(null, sp.blockPosition(), SoundEvents.FISHING_BOBBER_THROW, SoundSource.PLAYERS, 0.9f, 0.7f);
                sl.playSound(null, sp.blockPosition(), SoundEvents.CHAIN_STEP, SoundSource.PLAYERS, 0.85f, 1.5f);
            }
            return InteractionResult.SUCCESS;
        }
    }
}
