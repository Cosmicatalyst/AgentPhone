package com.cosmic.agentphone.client;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

public final class PhoneClientState {
    private PhoneClientState() {}

    public record SmsEntry(String sender, String text, String time, boolean outgoing) {}
    public record IntelEntry(String title, String body, String classification, String time) {}

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");
    private static final Random RNG = new Random();

    public static final List<String> contacts = new ArrayList<>();
    public static final Map<String, List<SmsEntry>> conversations = new LinkedHashMap<>();
    public static final List<IntelEntry> intelList = new ArrayList<>();

    public static String selectedContact = "";
    public static int unreadCount = 0;

    // Call state: IDLE | RINGING_OUT | RINGING_IN | ACTIVE
    public static String callState = "IDLE";
    public static String callPeer = "";
    public static String callDisplay = "";
    public static boolean voiceLinked = false;
    public static boolean svcReady = false;
    public static boolean loopbackActive = false;
    public static boolean callMuted = false;
    public static boolean callSpeaker = false;
    public static boolean phoneFilter = true;
    public static long callConnectedAtMs = 0L;

    // Burner mode
    public static boolean burnerMode = false;
    public static String burnerAlias = generateRandomAlias();

    // HUD Toast Notification
    public static String toastTitle = "";
    public static String toastBody = "";
    public static int toastColor = 0xFFDC2626;
    public static int toastTicksLeft = 0;

    static {
        intelList.add(new IntelEntry(
                "AGENCY OS // ENCRYPTED LINK",
                "Zero-trace comms active. Use MSG for encrypted SMS, CALL for isolated voice channels, and BURN to purge local logs mid-operation. Directors can push live intel with /phone intel.",
                "BRIEFING // CLEARANCE 4",
                "00:00"
        ));
    }

    public static String nowTime() {
        return LocalTime.now().format(TIME_FMT);
    }

    public static String generateRandomAlias() {
        return "GHOST-" + (1000 + RNG.nextInt(9000));
    }

    public static String activeOutgoingAlias() {
        if (!burnerMode) return "";
        String a = burnerAlias == null ? "" : burnerAlias.trim();
        return a.isEmpty() ? "UNKNOWN" : a;
    }

    public static void addSms(String peerKey, String displayFrom, String text, boolean outgoing) {
        conversations.computeIfAbsent(peerKey, k -> new ArrayList<>())
                .add(new SmsEntry(displayFrom, text, nowTime(), outgoing));
        if (selectedContact.isEmpty()) {
            selectedContact = peerKey;
        }
        if (!outgoing) {
            unreadCount++;
            showToast("SMS // " + displayFrom, text, 0xFFDC2626, 130);
        }
    }

    public static void addIntel(String title, String body, String classification) {
        intelList.add(0, new IntelEntry(title, body, classification, nowTime()));
        showToast("CLASSIFIED INTEL", title, 0xFFF59E0B, 160);
    }

    public static void showToast(String title, String body, int accentColor, int ticks) {
        toastTitle = title;
        toastBody = body;
        toastColor = accentColor;
        toastTicksLeft = ticks;
    }

    public static void wipeLocalData(String reason) {
        conversations.clear();
        unreadCount = 0;
        burnerAlias = generateRandomAlias();
        callState = "IDLE";
        callPeer = "";
        callDisplay = "";
        voiceLinked = false;
        showToast("BURNER WIPED", reason, 0xFFEF4444, 140);
    }

    public static String formatCallDuration() {
        if (!"ACTIVE".equals(callState) || callConnectedAtMs <= 0) return "00:00";
        long sec = Math.max(0, (System.currentTimeMillis() - callConnectedAtMs) / 1000L);
        return String.format("%02d:%02d", sec / 60, sec % 60);
    }
}
