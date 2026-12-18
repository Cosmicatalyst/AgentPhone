package com.cosmic.agentphone.voice;

import de.maxhenkel.voicechat.api.Group;
import de.maxhenkel.voicechat.api.VoicechatApi;
import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.VoicechatServerStartedEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Optional Simple Voice Chat plugin — automatically creates isolated encrypted
 * voice channels whenever two players connect a call on AgentPhone.
 */
public class AgentVoicePlugin implements VoicechatPlugin {
    private volatile VoicechatServerApi serverApi;
    private final Map<UUID, UUID> playerToGroupId = new ConcurrentHashMap<>();

    @Override
    public String getPluginId() {
        return "agentphone";
    }

    @Override
    public void initialize(VoicechatApi api) {
        // Registered on startup
    }

    @Override
    public void registerEvents(EventRegistration registration) {
        registration.registerEvent(VoicechatServerStartedEvent.class, this::onServerStarted);
    }

    private void onServerStarted(VoicechatServerStartedEvent event) {
        this.serverApi = event.getVoicechat();
        AgentVoiceBridge.setHandler(new AgentVoiceBridge.VoiceHandler() {
            @Override
            public boolean connectCall(UUID caller, UUID callee, String label) {
                return createAndJoinGroup(caller, callee, label);
            }

            @Override
            public void endCall(UUID playerA, UUID playerB) {
                leaveAndCleanGroup(playerA, playerB);
            }
        });
    }

    private boolean createAndJoinGroup(UUID caller, UUID callee, String label) {
        VoicechatServerApi api = this.serverApi;
        if (api == null) return false;

        VoicechatConnection connA = api.getConnectionOf(caller);
        VoicechatConnection connB = api.getConnectionOf(callee);
        if (connA == null && connB == null) return false;

        String safeName = ("CALL " + label).replaceAll("[^A-Za-z0-9 _-]", "");
        if (safeName.length() > 24) safeName = safeName.substring(0, 24);

        Group group = api.groupBuilder()
                .setPersistent(false)
                .setName(safeName)
                .setPassword(UUID.randomUUID().toString())
                .setType(Group.Type.ISOLATED)
                .build();

        if (connA != null) {
            connA.setGroup(group);
            playerToGroupId.put(caller, group.getId());
        }
        if (connB != null) {
            connB.setGroup(group);
            playerToGroupId.put(callee, group.getId());
        }
        return true;
    }

    private void leaveAndCleanGroup(UUID playerA, UUID playerB) {
        VoicechatServerApi api = this.serverApi;
        if (api == null) return;

        UUID groupId = null;
        if (playerA != null) {
            UUID g = playerToGroupId.remove(playerA);
            if (g != null) groupId = g;
            VoicechatConnection conn = api.getConnectionOf(playerA);
            if (conn != null) conn.setGroup(null);
        }
        if (playerB != null) {
            UUID g = playerToGroupId.remove(playerB);
            if (g != null) groupId = g;
            VoicechatConnection conn = api.getConnectionOf(playerB);
            if (conn != null) conn.setGroup(null);
        }
        if (groupId != null) {
            api.removeGroup(groupId);
        }
    }
}
