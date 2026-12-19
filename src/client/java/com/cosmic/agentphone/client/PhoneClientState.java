package com.cosmic.agentphone.client;

import net.minecraft.client.Minecraft;

import java.time.LocalDate;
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
    public record WaypointEntry(String name, int x, int y, int z, String source) {}
    public record CameraEntry(String id, int x, int y, int z) {}

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter CLOCK_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("EEE, MMM dd");
    private static final Random RNG = new Random();

    // Lock screen & PIN
    public static boolean lockEnabled = true;
    public static boolean unlocked = false;
    public static String savedPin = "0047";

    // Contacts & SMS
    public static final List<String> contacts = new ArrayList<>();
    public static final List<String> savedCustomContacts = new ArrayList<>();
    public static final Map<String, List<SmsEntry>> conversations = new LinkedHashMap<>();
    public static final List<IntelEntry> intelList = new ArrayList<>();
    public static String selectedContact = "";
    public static int unreadCount = 0;

    // Banking & ATM
    public static int bankBalance = 1000;
    public static String bankNotice = "ICA ENCRYPTED LEDGER READY";

    // Map & Waypoints
    public static final List<WaypointEntry> waypoints = new ArrayList<>();
    public static WaypointEntry activeWaypoint = null;

    // Security Cameras & Hacking
    public static final List<CameraEntry> cameras = new ArrayList<>();
    public static boolean cctvActive = false;
    public static String cctvLabel = "";
    public static String lastHackStatus = "READY — SELECT EXPLOIT";
    public static String hackDifficulty = "NORMAL"; // EASY, NORMAL, HARD
    public static String hackMode = "REALISTIC";    // REALISTIC (hexdump + root cmd) or ARCADE (hexdump + spacebar lock)
    public static boolean vpnBoostActive = false;
    public static final List<String> laptopTerminalLog = new ArrayList<>();

    static {
        laptopTerminalLog.add("AGENT-OS CYBER-DECK v3.1 // KERNEL 6.12-ICA");
        laptopTerminalLog.add("TOR ONION ROUTER CONNECTED [NODE: 192.168.47.1]");
        laptopTerminalLog.add("MODE: REALISTIC | DIFF: NORMAL (type 'help' to configure)");
    }

    public static void appendTerminal(String line) {
        laptopTerminalLog.add(line);
        while (laptopTerminalLog.size() > 60) {
            laptopTerminalLog.remove(0);
        }
    }

    // Phone Tactical Camera mode
    public static boolean cameraMode = false;
    public static int cameraFlashTicks = 0;
    public static int photosTaken = 0;

    // Call state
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

    // Falltolizer Superpowers & Zipline state (Mourning Call)
    public static boolean faltUnlocked = false;
    public static boolean faltGrabActive = false;
    public static String faltGrabTarget = "";
    public static boolean faltShieldActive = false;
    public static int darknessFreezeTicks = 0;
    public static boolean onZipline = false;

    // HUD Toast Notification
    public static String toastTitle = "";
    public static String toastBody = "";
    public static int toastColor = 0xFFDC2626;
    public static int toastTicksLeft = 0;

    static {
        intelList.add(new IntelEntry(
                "AGENCY OS v2.0 // ONLINE",
                "Default PIN: 0047 (changeable in LOCK). Apps: Encrypted SMS, Simple Voice Chat Calls (300-3400Hz + 3D Speakerphone), ATM Banking, GPS Waypoints, Tactical Camera, Watch Dogs CCTV/ATM Hacking & Darknet.",
                "BRIEFING // CLEARANCE 4",
                "00:00"
        ));
    }

    public static String nowTime() {
        return LocalTime.now().format(TIME_FMT);
    }

    public static String nowClock() {
        return LocalTime.now().format(CLOCK_FMT);
    }

    public static String nowDate() {
        return LocalDate.now().format(DATE_FMT).toUpperCase();
    }

    public static String formatMinecraftTime() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return "DAY 0 · 00:00 MC";
        long dayTime = mc.level.getDayTime();
        long day = dayTime / 24000L;
        long ticksInDay = dayTime % 24000L;
        int totalMinutes = (int) (((ticksInDay + 6000L) % 24000L) * 60L / 1000L);
        int hours = (totalMinutes / 60) % 24;
        int mins = totalMinutes % 60;
        return String.format("DAY %d · %02d:%02d MC", day, hours, mins);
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

    public static void addWaypoint(String name, int x, int y, int z, String source, boolean autoTrack) {
        waypoints.removeIf(w -> w.name().equalsIgnoreCase(name));
        WaypointEntry wp = new WaypointEntry(name, x, y, z, source);
        waypoints.add(0, wp);
        if (autoTrack) activeWaypoint = wp;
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
        cctvActive = false;
        cameraMode = false;
        unlocked = false;
        showToast("BURNER WIPED", reason, 0xFFEF4444, 140);
    }

    public static String formatCallDuration() {
        if (!"ACTIVE".equals(callState) || callConnectedAtMs <= 0) return "00:00";
        long sec = Math.max(0, (System.currentTimeMillis() - callConnectedAtMs) / 1000L);
        return String.format("%02d:%02d", sec / 60, sec % 60);
    }
}
