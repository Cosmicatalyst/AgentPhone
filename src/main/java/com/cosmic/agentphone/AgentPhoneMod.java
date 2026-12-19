package com.cosmic.agentphone;

import com.cosmic.agentphone.net.MourningPayloads;
import com.cosmic.agentphone.net.PhonePayloads;
import com.cosmic.agentphone.voice.AgentVoiceBridge;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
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
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Collection;
import java.util.function.Function;

public class AgentPhoneMod implements ModInitializer {
    public static final String MOD_ID = "agentphone";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static Item AGENT_PHONE;
    public static Item BURNER_PHONE;
    public static Item CASH_BILL;
    public static Item RESURRECTION_VECTOR;
    public static Item BASKETBALL;
    public static Item SILENCED_PISTOL;
    public static Item SMOKE_GRENADE;
    public static Item GRAPPLING_HOOK;
    public static Item ICA_KEYCARD;

    public static Block ATM_BLOCK;
    public static Item ATM_ITEM;
    public static Block SECURITY_CAMERA_BLOCK;
    public static Item SECURITY_CAMERA_ITEM;
    public static Block HACKER_LAPTOP_BLOCK;
    public static Item HACKER_LAPTOP_ITEM;
    public static Block ZIPLINE_ANCHOR_BLOCK;
    public static Item ZIPLINE_ANCHOR_ITEM;
    public static Block RESURRECTION_MACHINE_BLOCK;
    public static Item RESURRECTION_MACHINE_ITEM;

    private static Item registerItem(String name, Function<Item.Properties, Item> factory) {
        Identifier id = Identifier.fromNamespaceAndPath(MOD_ID, name);
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id);
        return Registry.register(BuiltInRegistries.ITEM, key, factory.apply(new Item.Properties().setId(key)));
    }

    private static Block registerBlock(String name, Function<BlockBehaviour.Properties, Block> factory, float strength) {
        Identifier id = Identifier.fromNamespaceAndPath(MOD_ID, name);
        ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, id);
        BlockBehaviour.Properties props = BlockBehaviour.Properties.of()
                .setId(key)
                .strength(strength)
                .sound(SoundType.METAL);
        return Registry.register(BuiltInRegistries.BLOCK, key, factory.apply(props));
    }

    private static Item registerBlockItem(String name, Block block) {
        Identifier id = Identifier.fromNamespaceAndPath(MOD_ID, name);
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id);
        Item.Properties props = new Item.Properties().setId(key).useBlockDescriptionPrefix();
        return Registry.register(BuiltInRegistries.ITEM, key, new BlockItem(block, props));
    }

    @Override
    public void onInitialize() {
        AGENT_PHONE = registerItem("agent_phone", p -> new AgentPhoneItem(p.stacksTo(1), false));
        BURNER_PHONE = registerItem("burner_phone", p -> new AgentPhoneItem(p.stacksTo(1), true));
        CASH_BILL = registerItem("cash_bill", p -> new Item(p.stacksTo(64)));
        RESURRECTION_VECTOR = registerItem("resurrection_vector", p -> new AgentGearItems.ResurrectionVectorItem(p.stacksTo(1)));
        BASKETBALL = registerItem("basketball", p -> new AgentGearItems.BasketballItem(p.stacksTo(1)));
        SILENCED_PISTOL = registerItem("silenced_pistol", p -> new AgentGearItems.SilencedPistolItem(p.stacksTo(1)));
        SMOKE_GRENADE = registerItem("smoke_grenade", p -> new AgentGearItems.SmokeGrenadeItem(p.stacksTo(16)));
        GRAPPLING_HOOK = registerItem("grappling_hook", p -> new AgentGearItems.GrapplingHookItem(p.stacksTo(1)));
        ICA_KEYCARD = registerItem("ica_keycard", p -> new Item(p.stacksTo(1)));

        {
            Identifier aid = Identifier.fromNamespaceAndPath(MOD_ID, "atm");
            ResourceKey<Block> abKey = ResourceKey.create(Registries.BLOCK, aid);
            BlockBehaviour.Properties abProps = BlockBehaviour.Properties.of()
                    .setId(abKey)
                    .strength(3.0f)
                    .sound(SoundType.METAL)
                    .noOcclusion();
            ATM_BLOCK = Registry.register(BuiltInRegistries.BLOCK, abKey, new AtmBlock(abProps));
            ATM_ITEM = registerBlockItem("atm", ATM_BLOCK);
        }

        {
            Identifier cid = Identifier.fromNamespaceAndPath(MOD_ID, "security_camera");
            ResourceKey<Block> cbKey = ResourceKey.create(Registries.BLOCK, cid);
            BlockBehaviour.Properties cbProps = BlockBehaviour.Properties.of()
                    .setId(cbKey)
                    .strength(1.5f)
                    .sound(SoundType.METAL)
                    .noOcclusion();
            SECURITY_CAMERA_BLOCK = Registry.register(BuiltInRegistries.BLOCK, cbKey, new SecurityCameraBlock(cbProps));
            SECURITY_CAMERA_ITEM = registerBlockItem("security_camera", SECURITY_CAMERA_BLOCK);
        }

        {
            Identifier lid = Identifier.fromNamespaceAndPath(MOD_ID, "hacker_laptop");
            ResourceKey<Block> bKey = ResourceKey.create(Registries.BLOCK, lid);
            BlockBehaviour.Properties bProps = BlockBehaviour.Properties.of()
                    .setId(bKey)
                    .strength(1.5f)
                    .sound(SoundType.METAL)
                    .noOcclusion();
            HACKER_LAPTOP_BLOCK = Registry.register(BuiltInRegistries.BLOCK, bKey, new HackerLaptopBlock(bProps));

            ResourceKey<Item> iKey = ResourceKey.create(Registries.ITEM, lid);
            Item.Properties iProps = new Item.Properties().setId(iKey).useBlockDescriptionPrefix().stacksTo(1);
            HACKER_LAPTOP_ITEM = Registry.register(BuiltInRegistries.ITEM, iKey, new HackerLaptopBlockItem(HACKER_LAPTOP_BLOCK, iProps));
        }

        {
            Identifier zid = Identifier.fromNamespaceAndPath(MOD_ID, "zipline_anchor");
            ResourceKey<Block> zbKey = ResourceKey.create(Registries.BLOCK, zid);
            BlockBehaviour.Properties zbProps = BlockBehaviour.Properties.of()
                    .setId(zbKey)
                    .strength(2.0f)
                    .sound(SoundType.METAL)
                    .noOcclusion();
            ZIPLINE_ANCHOR_BLOCK = Registry.register(BuiltInRegistries.BLOCK, zbKey, new ZiplineAnchorBlock(zbProps));
            ZIPLINE_ANCHOR_ITEM = registerBlockItem("zipline_anchor", ZIPLINE_ANCHOR_BLOCK);
        }

        {
            Identifier rid = Identifier.fromNamespaceAndPath(MOD_ID, "resurrection_machine");
            ResourceKey<Block> rbKey = ResourceKey.create(Registries.BLOCK, rid);
            BlockBehaviour.Properties rbProps = BlockBehaviour.Properties.of()
                    .setId(rbKey)
                    .strength(4.0f)
                    .sound(SoundType.METAL)
                    .lightLevel(s -> 15)
                    .noOcclusion();
            RESURRECTION_MACHINE_BLOCK = Registry.register(BuiltInRegistries.BLOCK, rbKey, new ResurrectionMachineBlock(rbProps));
            RESURRECTION_MACHINE_ITEM = registerBlockItem("resurrection_machine", RESURRECTION_MACHINE_BLOCK);
        }

        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries -> {
            entries.accept(AGENT_PHONE);
            entries.accept(BURNER_PHONE);
            entries.accept(HACKER_LAPTOP_ITEM);
            entries.accept(RESURRECTION_MACHINE_ITEM);
            entries.accept(RESURRECTION_VECTOR);
            entries.accept(BASKETBALL);
            entries.accept(SILENCED_PISTOL);
            entries.accept(SMOKE_GRENADE);
            entries.accept(GRAPPLING_HOOK);
            entries.accept(ICA_KEYCARD);
            entries.accept(ZIPLINE_ANCHOR_ITEM);
            entries.accept(CASH_BILL);
            entries.accept(ATM_ITEM);
            entries.accept(SECURITY_CAMERA_ITEM);
        });

        PhonePayloads.register();
        MourningPayloads.register();

        // Client -> Server handlers
        ServerPlayNetworking.registerGlobalReceiver(PhonePayloads.SendSmsC2S.TYPE, (payload, ctx) ->
                ctx.server().execute(() -> PhoneServerManager.handleSendSms(ctx.player(), payload))
        );
        ServerPlayNetworking.registerGlobalReceiver(PhonePayloads.CallActionC2S.TYPE, (payload, ctx) ->
                ctx.server().execute(() -> PhoneServerManager.handleCallAction(ctx.player(), payload))
        );
        ServerPlayNetworking.registerGlobalReceiver(PhonePayloads.CallOptionC2S.TYPE, (payload, ctx) ->
                ctx.server().execute(() -> PhoneServerManager.handleCallOption(ctx.player(), payload))
        );
        ServerPlayNetworking.registerGlobalReceiver(PhonePayloads.BurnerWipeC2S.TYPE, (payload, ctx) ->
                ctx.server().execute(() -> PhoneServerManager.handleBurnerWipe(ctx.player(), payload.destroyHeldBurner()))
        );
        ServerPlayNetworking.registerGlobalReceiver(PhonePayloads.BankActionC2S.TYPE, (payload, ctx) ->
                ctx.server().execute(() -> PhoneServerManager.handleBankAction(ctx.player(), payload))
        );
        ServerPlayNetworking.registerGlobalReceiver(PhonePayloads.HackActionC2S.TYPE, (payload, ctx) ->
                ctx.server().execute(() -> PhoneServerManager.handleHackAction(ctx.player(), payload))
        );
        ServerPlayNetworking.registerGlobalReceiver(PhonePayloads.BlackMarketBuyC2S.TYPE, (payload, ctx) ->
                ctx.server().execute(() -> PhoneServerManager.handleBlackMarketBuy(ctx.player(), payload.itemId()))
        );
        ServerPlayNetworking.registerGlobalReceiver(PhonePayloads.ShareWaypointC2S.TYPE, (payload, ctx) ->
                ctx.server().execute(() -> PhoneServerManager.handleShareWaypoint(ctx.player(), payload))
        );
        ServerPlayNetworking.registerGlobalReceiver(MourningPayloads.FaltAbilityC2S.TYPE, (payload, ctx) ->
                ctx.server().execute(() -> FaltAbilityManager.handleAbility(ctx.player(), payload.ability()))
        );
        ServerPlayNetworking.registerGlobalReceiver(MourningPayloads.ResurrectPlayerC2S.TYPE, (payload, ctx) ->
                ctx.server().execute(() -> ResurrectionManager.triggerResurrection(ctx.player(), payload.targetName()))
        );

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
                server.execute(() -> {
                    PhoneServerManager.syncContactsAll(server);
                    FaltAbilityManager.onPlayerJoin(handler.player);
                    ResurrectionManager.onPlayerJoin(handler.player);
                })
        );
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                server.execute(() -> {
                    PhoneServerManager.onDisconnect(handler.player);
                    FaltAbilityManager.onPlayerDisconnect(handler.player);
                    ZiplineManager.onDisconnect(handler.player);
                    PhoneServerManager.syncContactsAll(server);
                })
        );

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            PhoneServerManager.tickServer(server);
            FaltAbilityManager.tickServer(server);
            ZiplineManager.tickServer(server);
            ResurrectionManager.tickServer(server);
            AgentGearItems.tickServer(server);
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((dead, source) -> {
            PhoneServerManager.onEntityDeath(dead, source);
            if (dead instanceof ServerPlayer sp) {
                ResurrectionManager.recordPlayerDeath(sp);
            }
        });
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (entity instanceof ServerPlayer sp
                    && source.is(net.minecraft.tags.DamageTypeTags.IS_FALL)
                    && (ZiplineManager.hasFallImmunity(sp.getUUID()) || AgentGearItems.hasGrappleFallImmunity(sp.getUUID()))) {
                return false;
            }
            return FaltAbilityManager.allowDamage(entity, source, amount);
        });

        // Director & Player commands
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            dispatcher.register(Commands.literal("phone")
                    .then(Commands.literal("give")
                            .executes(ctx -> {
                                ServerPlayer sp = ctx.getSource().getPlayerOrException();
                                sp.getInventory().add(new ItemStack(AGENT_PHONE));
                                sp.getInventory().add(new ItemStack(BURNER_PHONE));
                                sp.getInventory().add(new ItemStack(HACKER_LAPTOP_ITEM));
                                sp.getInventory().add(new ItemStack(RESURRECTION_MACHINE_ITEM));
                                sp.getInventory().add(new ItemStack(RESURRECTION_VECTOR));
                                sp.getInventory().add(new ItemStack(BASKETBALL));
                                sp.getInventory().add(new ItemStack(SILENCED_PISTOL));
                                sp.getInventory().add(new ItemStack(SMOKE_GRENADE, 4));
                                sp.getInventory().add(new ItemStack(GRAPPLING_HOOK));
                                sp.getInventory().add(new ItemStack(ICA_KEYCARD));
                                sp.getInventory().add(new ItemStack(ZIPLINE_ANCHOR_ITEM, 4));
                                sp.getInventory().add(new ItemStack(ATM_ITEM));
                                sp.getInventory().add(new ItemStack(SECURITY_CAMERA_ITEM, 4));
                                sp.getInventory().add(new ItemStack(CASH_BILL, 5));
                                return 1;
                            })
                    )
                    .then(Commands.literal("money")
                            .then(Commands.argument("target", EntityArgument.player())
                                    .then(Commands.argument("amount", IntegerArgumentType.integer(0))
                                            .executes(ctx -> {
                                                ServerPlayer target = EntityArgument.getPlayer(ctx, "target");
                                                int amt = IntegerArgumentType.getInteger(ctx, "amount");
                                                PhoneServerManager.setBalance(target, amt, "BANK BALANCE SET TO $" + amt);
                                                ctx.getSource().sendSuccess(() -> Component.literal("[AgentPhone] Set " + target.getGameProfile().name() + "'s bank balance to $" + amt), false);
                                                return 1;
                                            })
                                    )
                            )
                    )
                    .then(Commands.literal("camname")
                            .then(Commands.argument("name", StringArgumentType.greedyString())
                                    .executes(ctx -> {
                                        ServerPlayer sp = ctx.getSource().getPlayerOrException();
                                        String name = StringArgumentType.getString(ctx, "name");
                                        if (PhoneServerManager.renameNearestCamera(sp, name)) {
                                            ctx.getSource().sendSuccess(() -> Component.literal("[AgentPhone] Renamed nearest Security Camera to: " + name), false);
                                            return 1;
                                        }
                                        ctx.getSource().sendFailure(Component.literal("[AgentPhone] No Security Camera within 12 blocks."));
                                        return 0;
                                    })
                            )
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
                                if (!AgentVoiceBridge.isAvailable()) {
                                    ctx.getSource().sendFailure(Component.literal("[AgentPhone] Simple Voice Chat server is not active."));
                                    return 0;
                                }
                                boolean on = AgentVoiceBridge.toggleLoopback(sp.getUUID());
                                ServerPlayNetworking.send(sp, new PhonePayloads.VoiceStatusS2C(true, on));
                                ctx.getSource().sendSuccess(() -> Component.literal(
                                        on ? "[AgentPhone] Telephone Mic Loopback ON — speak to hear the 300-3400 Hz phone filter!"
                                           : "[AgentPhone] Telephone Mic Loopback OFF."
                                ), false);
                                return 1;
                            })
                    )
            );

            // Falltolizer Superpowers grant/revoke commands (/falt grant <player> | /falt revoke <player>)
            dispatcher.register(Commands.literal("falt")
                    .then(Commands.literal("grant")
                            .then(Commands.argument("target", EntityArgument.player())
                                    .executes(ctx -> {
                                        ServerPlayer target = EntityArgument.getPlayer(ctx, "target");
                                        FaltAbilityManager.grantPowers(target);
                                        ctx.getSource().sendSuccess(() -> Component.literal("[Mourning Call] Granted Falltolizer's abilities to " + target.getGameProfile().name() + "! ([Z] Grab, [X] Beam, [C] Shield, [R] Freeze)"), false);
                                        return 1;
                                    })
                            )
                    )
                    .then(Commands.literal("revoke")
                            .then(Commands.argument("target", EntityArgument.player())
                                    .executes(ctx -> {
                                        ServerPlayer target = EntityArgument.getPlayer(ctx, "target");
                                        FaltAbilityManager.revokePowers(target);
                                        ctx.getSource().sendSuccess(() -> Component.literal("[Mourning Call] Revoked Falltolizer's abilities from " + target.getGameProfile().name()), false);
                                        return 1;
                                    })
                            )
                    )
            );
            // Resurrection Machine & Vector director commands (/resurrect build | /resurrect add <name>)
            dispatcher.register(Commands.literal("resurrect")
                    .then(Commands.literal("build")
                            .executes(ctx -> {
                                ServerPlayer sp = ctx.getSource().getPlayerOrException();
                                if (sp.level() instanceof net.minecraft.server.level.ServerLevel sl) {
                                    net.minecraft.world.phys.Vec3 fwd = sp.getLookAngle().multiply(1, 0, 1);
                                    if (fwd.lengthSqr() < 0.01) fwd = new net.minecraft.world.phys.Vec3(0, 0, 1);
                                    net.minecraft.core.BlockPos center = net.minecraft.core.BlockPos.containing(
                                            sp.position().add(fwd.normalize().scale(6.0))
                                    );
                                    ResurrectionManager.buildGiantContraption(sl, center);
                                }
                                return 1;
                            })
                    )
                    .then(Commands.literal("add")
                            .then(Commands.argument("name", StringArgumentType.word())
                                    .executes(ctx -> {
                                        String n = StringArgumentType.getString(ctx, "name");
                                        ResurrectionManager.addFallenManually(n);
                                        return 1;
                                    })
                            )
                    )
            );
        });

        LOGGER.info("Mourning Call v4.2.0 initialized — Giant Beacon Resurrection Contraption, Playable Bouncing Basketball, Agent Gear & Falltolizer Powers!");
    }
}
