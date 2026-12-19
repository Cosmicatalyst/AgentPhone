package com.cosmic.agentphone.net;

import com.cosmic.agentphone.AgentPhoneMod;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.List;

/**
 * Network payloads for Mourning Call superpowers (Falltolizer), Ziplines, and Resurrection Vector.
 */
public final class MourningPayloads {
    private MourningPayloads() {}

    public record FaltAbilityC2S(String ability) implements CustomPacketPayload {
        public static final Type<FaltAbilityC2S> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(AgentPhoneMod.MOD_ID, "falt_ability_c2s"));
        public static final StreamCodec<RegistryFriendlyByteBuf, FaltAbilityC2S> CODEC =
                StreamCodec.composite(
                        ByteBufCodecs.STRING_UTF8, FaltAbilityC2S::ability,
                        FaltAbilityC2S::new
                );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record MourningStateS2C(
            boolean faltUnlocked,
            boolean grabActive,
            String grabTarget,
            boolean shieldActive,
            int freezeTicks,
            boolean onZipline
    ) implements CustomPacketPayload {
        public static final Type<MourningStateS2C> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(AgentPhoneMod.MOD_ID, "mourning_state_s2c"));
        public static final StreamCodec<RegistryFriendlyByteBuf, MourningStateS2C> CODEC =
                StreamCodec.composite(
                        ByteBufCodecs.BOOL, MourningStateS2C::faltUnlocked,
                        ByteBufCodecs.BOOL, MourningStateS2C::grabActive,
                        ByteBufCodecs.STRING_UTF8, MourningStateS2C::grabTarget,
                        ByteBufCodecs.BOOL, MourningStateS2C::shieldActive,
                        ByteBufCodecs.VAR_INT, MourningStateS2C::freezeTicks,
                        ByteBufCodecs.BOOL, MourningStateS2C::onZipline,
                        MourningStateS2C::new
                );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record OpenResurrectionS2C(List<String> fallenPlayers) implements CustomPacketPayload {
        public static final Type<OpenResurrectionS2C> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(AgentPhoneMod.MOD_ID, "open_resurrection_s2c"));
        public static final StreamCodec<RegistryFriendlyByteBuf, OpenResurrectionS2C> CODEC =
                StreamCodec.composite(
                        ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), OpenResurrectionS2C::fallenPlayers,
                        OpenResurrectionS2C::new
                );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record ResurrectPlayerC2S(String targetName) implements CustomPacketPayload {
        public static final Type<ResurrectPlayerC2S> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(AgentPhoneMod.MOD_ID, "resurrect_player_c2s"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ResurrectPlayerC2S> CODEC =
                StreamCodec.composite(
                        ByteBufCodecs.STRING_UTF8, ResurrectPlayerC2S::targetName,
                        ResurrectPlayerC2S::new
                );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public static void register() {
        PayloadTypeRegistry.playC2S().register(FaltAbilityC2S.TYPE, FaltAbilityC2S.CODEC);
        PayloadTypeRegistry.playS2C().register(MourningStateS2C.TYPE, MourningStateS2C.CODEC);
        PayloadTypeRegistry.playS2C().register(OpenResurrectionS2C.TYPE, OpenResurrectionS2C.CODEC);
        PayloadTypeRegistry.playC2S().register(ResurrectPlayerC2S.TYPE, ResurrectPlayerC2S.CODEC);
    }
}
