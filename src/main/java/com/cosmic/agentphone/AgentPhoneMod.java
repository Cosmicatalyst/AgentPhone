package com.cosmic.agentphone;

import com.cosmic.agentphone.net.PhonePayloads;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Collection;

public class AgentPhoneMod implements ModInitializer {
    public static final String MOD_ID = "agentphone";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static Item AGENT_PHONE;
    public static Item BURNER_PHONE;

    private static Item registerItem(String name, boolean burner) {
        Identifier id = Identifier.fromNamespaceAndPath(MOD_ID, name);
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id);
        Item.Properties props = new Item.Properties().setId(key).stacksTo(1);
        return Registry.register(BuiltInRegistries.ITEM, key, new AgentPhoneItem(props, burner));
    }

    @Override
    public void onInitialize() {
        AGENT_PHONE = registerItem("agent_phone", false);
        BURNER_PHONE = registerItem("burner_phone", true);

        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries -> {
            entries.accept(AGENT_PHONE);
            entries.accept(BURNER_PHONE);
        });

        PhonePayloads.register();

        // Client -> Server handlers
        ServerPlayNetworking.registerGlobalReceiver(PhonePayloads.SendSmsC2S.TYPE, (payload, context) ->
                context.server().execute(() -> PhoneServerManager.handleSendSms(context.player(), payload))
        );
        ServerPlayNetworking.registerGlobalReceiver(PhonePayloads.CallActionC2S.TYPE, (payload, context) ->
                context.server().execute(() -> PhoneServerManager.handleCallAction(context.player(), payload))
        );
        ServerPlayNetworking.registerGlobalReceiver(PhonePayloads.CallOptionC2S.TYPE, (payload, context) ->
                context.server().execute(() -> PhoneServerManager.handleCallOption(context.player(), payload))
        );
        ServerPlayNetworking.registerGlobalReceiver(PhonePayloads.BurnerWipeC2S.TYPE, (payload, context) ->
                context.server().execute(() -> PhoneServerManager.handleBurnerWipe(context.player(), payload.destroyHeldBurner()))
        );

        // Sync contacts on join/leave
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
                server.execute(() -> PhoneServerManager.syncContactsAll(server))
        );
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                server.execute(() -> {
                    PhoneServerManager.onDisconnect(handler.player);
                    PhoneServerManager.syncContactsAll(server);
                })
        );

        // Director & Player commands
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            dispatcher.register(Commands.literal("phone")
                    .then(Commands.literal("give")
                            .executes(ctx -> {
                                ServerPlayer sp = ctx.getSource().getPlayerOrException();
                                sp.getInventory().add(new ItemStack(AGENT_PHONE));
                                sp.getInventory().add(new ItemStack(BURNER_PHONE));
                                ctx.getSource().sendSuccess(() -> Component.literal("[AgentPhone] Issued Tactical Agent Phone + Burner Phone."), false);
                                return 1;
                            })
                    )
                    .then(Commands.literal("sms")
                            .then(Commands.argument("from", StringArgumentType.string())
                                    .then(Commands.argument("targets", EntityArgument.players())
                                            .then(Commands.argument("message", StringArgumentType.greedyString())
                                                    .executes(ctx -> {
                                                        String from = StringArgumentType.getString(ctx, "from");
                                                        Collection<ServerPlayer> targets = EntityArgument.getPlayers(ctx, "targets");
                                                        String msg = StringArgumentType.getString(ctx, "message");
                                                        for (ServerPlayer t : targets) {
                                                            PhoneServerManager.handleScriptedSms(from, t, msg);
                                                        }
                                                        ctx.getSource().sendSuccess(() -> Component.literal("[AgentPhone] Sent scripted SMS from " + from + " to " + targets.size() + " player(s)."), false);
                                                        return targets.size();
                                                    })
                                            )
                                    )
                            )
                    )
                    .then(Commands.literal("call")
                            .then(Commands.argument("from", StringArgumentType.string())
                                    .then(Commands.argument("target", EntityArgument.player())
                                            .executes(ctx -> {
                                                String from = StringArgumentType.getString(ctx, "from");
                                                ServerPlayer target = EntityArgument.getPlayer(ctx, "target");
                                                PhoneServerManager.handleScriptedCall(from, target);
                                                ctx.getSource().sendSuccess(() -> Component.literal("[AgentPhone] Triggered scripted call from " + from + " to " + target.getGameProfile().name()), false);
                                                return 1;
                                            })
                                    )
                            )
                    )
                    .then(Commands.literal("intel")
                            .then(Commands.argument("targets", EntityArgument.players())
                                    .then(Commands.argument("dossier", StringArgumentType.greedyString())
                                            .executes(ctx -> {
                                                Collection<ServerPlayer> targets = EntityArgument.getPlayers(ctx, "targets");
                                                String raw = StringArgumentType.getString(ctx, "dossier");
                                                String title = "CLASSIFIED INTEL";
                                                String body = raw;
                                                int sep = raw.indexOf('|');
                                                if (sep > 0) {
                                                    title = raw.substring(0, sep).trim();
                                                    body = raw.substring(sep + 1).trim();
                                                }
                                                PhonePayloads.IntelPushS2C pkt = new PhonePayloads.IntelPushS2C(title, body, "TOP SECRET // ICA");
                                                for (ServerPlayer t : targets) {
                                                    ServerPlayNetworking.send(t, pkt);
                                                }
                                                final String fTitle = title;
                                                ctx.getSource().sendSuccess(() -> Component.literal("[AgentPhone] Pushed intel dossier '" + fTitle + "' to " + targets.size() + " player(s)."), false);
                                                return targets.size();
                                            })
                                    )
                            )
                    )
                    .then(Commands.literal("burn")
                            .then(Commands.argument("target", EntityArgument.player())
                                    .executes(ctx -> {
                                        ServerPlayer target = EntityArgument.getPlayer(ctx, "target");
                                        PhoneServerManager.handleBurnerWipe(target, true);
                                        ctx.getSource().sendSuccess(() -> Component.literal("[AgentPhone] Remotely wiped burner device for " + target.getGameProfile().name()), false);
                                        return 1;
                                    })
                            )
                    )
                    .then(Commands.literal("loopback")
                            .executes(ctx -> {
                                ServerPlayer sp = ctx.getSource().getPlayerOrException();
                                if (!com.cosmic.agentphone.voice.AgentVoiceBridge.isAvailable()) {
                                    ctx.getSource().sendFailure(Component.literal("[AgentPhone] Simple Voice Chat server is not active."));
                                    return 0;
                                }
                                boolean on = com.cosmic.agentphone.voice.AgentVoiceBridge.toggleLoopback(sp.getUUID());
                                ServerPlayNetworking.send(sp, new PhonePayloads.VoiceStatusS2C(true, on));
                                ctx.getSource().sendSuccess(() -> Component.literal(
                                        on ? "[AgentPhone] Telephone Mic Loopback ON — speak into Simple Voice Chat to hear the 300-3400 Hz phone filter!"
                                           : "[AgentPhone] Telephone Mic Loopback OFF."
                                ), false);
                                return 1;
                            })
                    )
            );
        });

        LOGGER.info("AgentPhone initialized — clean open-source SMP phone ready!");
    }
}
