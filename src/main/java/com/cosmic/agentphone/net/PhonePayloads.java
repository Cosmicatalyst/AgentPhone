package com.cosmic.agentphone.net;

import com.cosmic.agentphone.AgentPhoneMod;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

public final class PhonePayloads {
    private PhonePayloads() {}

    public static void register() {
        // Server -> Client
        PayloadTypeRegistry.playS2C().register(OpenPhoneS2C.TYPE, OpenPhoneS2C.CODEC);
        PayloadTypeRegistry.playS2C().register(ContactsSyncS2C.TYPE, ContactsSyncS2C.CODEC);
        PayloadTypeRegistry.playS2C().register(VoiceStatusS2C.TYPE, VoiceStatusS2C.CODEC);
        PayloadTypeRegistry.playS2C().register(BankSyncS2C.TYPE, BankSyncS2C.CODEC);
        PayloadTypeRegistry.playS2C().register(CamerasSyncS2C.TYPE, CamerasSyncS2C.CODEC);
        PayloadTypeRegistry.playS2C().register(CctvStateS2C.TYPE, CctvStateS2C.CODEC);
        PayloadTypeRegistry.playS2C().register(WaypointPushS2C.TYPE, WaypointPushS2C.CODEC);
        PayloadTypeRegistry.playS2C().register(HackResultS2C.TYPE, HackResultS2C.CODEC);
        PayloadTypeRegistry.playS2C().register(ReceiveSmsS2C.TYPE, ReceiveSmsS2C.CODEC);
        PayloadTypeRegistry.playS2C().register(CallStateS2C.TYPE, CallStateS2C.CODEC);
        PayloadTypeRegistry.playS2C().register(IntelPushS2C.TYPE, IntelPushS2C.CODEC);
        PayloadTypeRegistry.playS2C().register(BurnerWipeS2C.TYPE, BurnerWipeS2C.CODEC);

        // Client -> Server
        PayloadTypeRegistry.playC2S().register(SendSmsC2S.TYPE, SendSmsC2S.CODEC);
        PayloadTypeRegistry.playC2S().register(CallActionC2S.TYPE, CallActionC2S.CODEC);
        PayloadTypeRegistry.playC2S().register(CallOptionC2S.TYPE, CallOptionC2S.CODEC);
        PayloadTypeRegistry.playC2S().register(BurnerWipeC2S.TYPE, BurnerWipeC2S.CODEC);
        PayloadTypeRegistry.playC2S().register(BankActionC2S.TYPE, BankActionC2S.CODEC);
        PayloadTypeRegistry.playC2S().register(HackActionC2S.TYPE, HackActionC2S.CODEC);
        PayloadTypeRegistry.playC2S().register(BlackMarketBuyC2S.TYPE, BlackMarketBuyC2S.CODEC);
        PayloadTypeRegistry.playC2S().register(ShareWaypointC2S.TYPE, ShareWaypointC2S.CODEC);
    }

    public record OpenPhoneS2C(String initialTab, boolean atAtm) implements CustomPacketPayload {
        public static final Type<OpenPhoneS2C> TYPE = new Type<>(Identifier.fromNamespaceAndPath(AgentPhoneMod.MOD_ID, "open_phone"));
        public static final StreamCodec<RegistryFriendlyByteBuf, OpenPhoneS2C> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, OpenPhoneS2C::initialTab,
                ByteBufCodecs.BOOL, OpenPhoneS2C::atAtm,
                OpenPhoneS2C::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record ContactsSyncS2C(List<String> players) implements CustomPacketPayload {
        public static final Type<ContactsSyncS2C> TYPE = new Type<>(Identifier.fromNamespaceAndPath(AgentPhoneMod.MOD_ID, "contacts_sync"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ContactsSyncS2C> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), ContactsSyncS2C::players,
                list -> new ContactsSyncS2C(new ArrayList<>(list))
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record VoiceStatusS2C(boolean svcInstalled, boolean loopbackActive) implements CustomPacketPayload {
        public static final Type<VoiceStatusS2C> TYPE = new Type<>(Identifier.fromNamespaceAndPath(AgentPhoneMod.MOD_ID, "voice_status"));
        public static final StreamCodec<RegistryFriendlyByteBuf, VoiceStatusS2C> CODEC = StreamCodec.composite(
                ByteBufCodecs.BOOL, VoiceStatusS2C::svcInstalled,
                ByteBufCodecs.BOOL, VoiceStatusS2C::loopbackActive,
                VoiceStatusS2C::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record BankSyncS2C(int balance, String notice) implements CustomPacketPayload {
        public static final Type<BankSyncS2C> TYPE = new Type<>(Identifier.fromNamespaceAndPath(AgentPhoneMod.MOD_ID, "bank_sync"));
        public static final StreamCodec<RegistryFriendlyByteBuf, BankSyncS2C> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, BankSyncS2C::balance,
                ByteBufCodecs.STRING_UTF8, BankSyncS2C::notice,
                BankSyncS2C::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record CamerasSyncS2C(List<String> cameras) implements CustomPacketPayload {
        public static final Type<CamerasSyncS2C> TYPE = new Type<>(Identifier.fromNamespaceAndPath(AgentPhoneMod.MOD_ID, "cameras_sync"));
        public static final StreamCodec<RegistryFriendlyByteBuf, CamerasSyncS2C> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), CamerasSyncS2C::cameras,
                list -> new CamerasSyncS2C(new ArrayList<>(list))
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record CctvStateS2C(boolean active, String camLabel) implements CustomPacketPayload {
        public static final Type<CctvStateS2C> TYPE = new Type<>(Identifier.fromNamespaceAndPath(AgentPhoneMod.MOD_ID, "cctv_state"));
        public static final StreamCodec<RegistryFriendlyByteBuf, CctvStateS2C> CODEC = StreamCodec.composite(
                ByteBufCodecs.BOOL, CctvStateS2C::active,
                ByteBufCodecs.STRING_UTF8, CctvStateS2C::camLabel,
                CctvStateS2C::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record WaypointPushS2C(String name, int x, int y, int z, String from) implements CustomPacketPayload {
        public static final Type<WaypointPushS2C> TYPE = new Type<>(Identifier.fromNamespaceAndPath(AgentPhoneMod.MOD_ID, "waypoint_push"));
        public static final StreamCodec<RegistryFriendlyByteBuf, WaypointPushS2C> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, WaypointPushS2C::name,
                ByteBufCodecs.VAR_INT, WaypointPushS2C::x,
                ByteBufCodecs.VAR_INT, WaypointPushS2C::y,
                ByteBufCodecs.VAR_INT, WaypointPushS2C::z,
                ByteBufCodecs.STRING_UTF8, WaypointPushS2C::from,
                WaypointPushS2C::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record HackResultS2C(boolean success, String title, String detail) implements CustomPacketPayload {
        public static final Type<HackResultS2C> TYPE = new Type<>(Identifier.fromNamespaceAndPath(AgentPhoneMod.MOD_ID, "hack_result"));
        public static final StreamCodec<RegistryFriendlyByteBuf, HackResultS2C> CODEC = StreamCodec.composite(
                ByteBufCodecs.BOOL, HackResultS2C::success,
                ByteBufCodecs.STRING_UTF8, HackResultS2C::title,
                ByteBufCodecs.STRING_UTF8, HackResultS2C::detail,
                HackResultS2C::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record SendSmsC2S(String targetName, String text, String senderAlias) implements CustomPacketPayload {
        public static final Type<SendSmsC2S> TYPE = new Type<>(Identifier.fromNamespaceAndPath(AgentPhoneMod.MOD_ID, "send_sms"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SendSmsC2S> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, SendSmsC2S::targetName,
                ByteBufCodecs.STRING_UTF8, SendSmsC2S::text,
                ByteBufCodecs.STRING_UTF8, SendSmsC2S::senderAlias,
                SendSmsC2S::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record ReceiveSmsS2C(String peerKey, String displayFrom, String text, boolean outgoing) implements CustomPacketPayload {
        public static final Type<ReceiveSmsS2C> TYPE = new Type<>(Identifier.fromNamespaceAndPath(AgentPhoneMod.MOD_ID, "receive_sms"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ReceiveSmsS2C> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, ReceiveSmsS2C::peerKey,
                ByteBufCodecs.STRING_UTF8, ReceiveSmsS2C::displayFrom,
                ByteBufCodecs.STRING_UTF8, ReceiveSmsS2C::text,
                ByteBufCodecs.BOOL, ReceiveSmsS2C::outgoing,
                ReceiveSmsS2C::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record CallActionC2S(String action, String targetName, String callerAlias) implements CustomPacketPayload {
        public static final Type<CallActionC2S> TYPE = new Type<>(Identifier.fromNamespaceAndPath(AgentPhoneMod.MOD_ID, "call_action"));
        public static final StreamCodec<RegistryFriendlyByteBuf, CallActionC2S> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, CallActionC2S::action,
                ByteBufCodecs.STRING_UTF8, CallActionC2S::targetName,
                ByteBufCodecs.STRING_UTF8, CallActionC2S::callerAlias,
                CallActionC2S::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record CallOptionC2S(String option, boolean enabled) implements CustomPacketPayload {
        public static final Type<CallOptionC2S> TYPE = new Type<>(Identifier.fromNamespaceAndPath(AgentPhoneMod.MOD_ID, "call_option"));
        public static final StreamCodec<RegistryFriendlyByteBuf, CallOptionC2S> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, CallOptionC2S::option,
                ByteBufCodecs.BOOL, CallOptionC2S::enabled,
                CallOptionC2S::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record CallStateS2C(String state, String peerName, String displayLabel, boolean voiceLinked) implements CustomPacketPayload {
        public static final Type<CallStateS2C> TYPE = new Type<>(Identifier.fromNamespaceAndPath(AgentPhoneMod.MOD_ID, "call_state"));
        public static final StreamCodec<RegistryFriendlyByteBuf, CallStateS2C> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, CallStateS2C::state,
                ByteBufCodecs.STRING_UTF8, CallStateS2C::peerName,
                ByteBufCodecs.STRING_UTF8, CallStateS2C::displayLabel,
                ByteBufCodecs.BOOL, CallStateS2C::voiceLinked,
                CallStateS2C::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record IntelPushS2C(String title, String body, String classification) implements CustomPacketPayload {
        public static final Type<IntelPushS2C> TYPE = new Type<>(Identifier.fromNamespaceAndPath(AgentPhoneMod.MOD_ID, "intel_push"));
        public static final StreamCodec<RegistryFriendlyByteBuf, IntelPushS2C> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, IntelPushS2C::title,
                ByteBufCodecs.STRING_UTF8, IntelPushS2C::body,
                ByteBufCodecs.STRING_UTF8, IntelPushS2C::classification,
                IntelPushS2C::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record BurnerWipeC2S(boolean destroyHeldBurner) implements CustomPacketPayload {
        public static final Type<BurnerWipeC2S> TYPE = new Type<>(Identifier.fromNamespaceAndPath(AgentPhoneMod.MOD_ID, "burner_wipe_c2s"));
        public static final StreamCodec<RegistryFriendlyByteBuf, BurnerWipeC2S> CODEC = StreamCodec.composite(
                ByteBufCodecs.BOOL, BurnerWipeC2S::destroyHeldBurner,
                BurnerWipeC2S::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record BurnerWipeS2C(String reason) implements CustomPacketPayload {
        public static final Type<BurnerWipeS2C> TYPE = new Type<>(Identifier.fromNamespaceAndPath(AgentPhoneMod.MOD_ID, "burner_wipe_s2c"));
        public static final StreamCodec<RegistryFriendlyByteBuf, BurnerWipeS2C> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, BurnerWipeS2C::reason,
                BurnerWipeS2C::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record BankActionC2S(String action, String target, int amount) implements CustomPacketPayload {
        public static final Type<BankActionC2S> TYPE = new Type<>(Identifier.fromNamespaceAndPath(AgentPhoneMod.MOD_ID, "bank_action"));
        public static final StreamCodec<RegistryFriendlyByteBuf, BankActionC2S> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, BankActionC2S::action,
                ByteBufCodecs.STRING_UTF8, BankActionC2S::target,
                ByteBufCodecs.VAR_INT, BankActionC2S::amount,
                BankActionC2S::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record HackActionC2S(String action, String target) implements CustomPacketPayload {
        public static final Type<HackActionC2S> TYPE = new Type<>(Identifier.fromNamespaceAndPath(AgentPhoneMod.MOD_ID, "hack_action"));
        public static final StreamCodec<RegistryFriendlyByteBuf, HackActionC2S> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, HackActionC2S::action,
                ByteBufCodecs.STRING_UTF8, HackActionC2S::target,
                HackActionC2S::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record BlackMarketBuyC2S(String itemId) implements CustomPacketPayload {
        public static final Type<BlackMarketBuyC2S> TYPE = new Type<>(Identifier.fromNamespaceAndPath(AgentPhoneMod.MOD_ID, "blackmarket_buy"));
        public static final StreamCodec<RegistryFriendlyByteBuf, BlackMarketBuyC2S> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, BlackMarketBuyC2S::itemId,
                BlackMarketBuyC2S::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record ShareWaypointC2S(String target, String wpName, int x, int y, int z) implements CustomPacketPayload {
        public static final Type<ShareWaypointC2S> TYPE = new Type<>(Identifier.fromNamespaceAndPath(AgentPhoneMod.MOD_ID, "share_waypoint"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ShareWaypointC2S> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, ShareWaypointC2S::target,
                ByteBufCodecs.STRING_UTF8, ShareWaypointC2S::wpName,
                ByteBufCodecs.VAR_INT, ShareWaypointC2S::x,
                ByteBufCodecs.VAR_INT, ShareWaypointC2S::y,
                ByteBufCodecs.VAR_INT, ShareWaypointC2S::z,
                ShareWaypointC2S::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }
}
