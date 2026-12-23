package ir.aminmdp.mygame.game;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

/** Persistent player profile: money, level, equipment, collection, settings. */
public class GameState {
    private static final String PREFS = "fishing_profile";

    public int money = 100;
    public int level = 1;
    public int xp = 0;
    public int totalCaught = 0;
    public float totalEarned = 0;
    public float bestWeightOverall = 0;

    public boolean[] ownedRods = new boolean[Definitions.RODS.length];
    public boolean[] ownedReels = new boolean[Definitions.REELS.length];
    public boolean[] ownedLines = new boolean[Definitions.LINES.length];
    public boolean[] ownedBaits = new boolean[Definitions.BAITS.length];
    public int eqRod = 0, eqReel = 0, eqLine = 0, eqBait = 0;

    public boolean[] unlockedLocations = new boolean[Definitions.LOCATIONS.length];
    public int[] caughtCount = new int[Definitions.FISH.length];
    public float[] bestWeight = new float[Definitions.FISH.length];
    public boolean[] challengeClaimed = new boolean[Definitions.CHALLENGES.length];

    // settings
    public int quality = 1;       // 0 low, 1 medium, 2 high
    public float musicVol = 0.7f;
    public float sfxVol = 0.8f;

    public GameState() {
        ownedRods[0] = true;
        ownedReels[0] = true;
        ownedLines[0] = true;
        ownedBaits[0] = true;
        unlockedLocations[0] = true;
    }

    public static GameState load(Context ctx) {
        GameState s = new GameState();
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String raw = sp.getString("data", null);
        if (raw == null) return s;
        try {
            JSONObject o = new JSONObject(raw);
            s.money = o.optInt("money", 100);
            s.level = Math.max(1, o.optInt("level", 1));
            s.xp = o.optInt("xp", 0);
            s.totalCaught = o.optInt("totalCaught", 0);
            s.totalEarned = (float) o.optDouble("totalEarned", 0);
            s.bestWeightOverall = (float) o.optDouble("bestWeightOverall", 0);
            readBools(o.optJSONArray("ownedRods"), s.ownedRods);
            readBools(o.optJSONArray("ownedReels"), s.ownedReels);
            readBools(o.optJSONArray("ownedLines"), s.ownedLines);
            readBools(o.optJSONArray("ownedBaits"), s.ownedBaits);
            readBools(o.optJSONArray("unlockedLocations"), s.unlockedLocations);
            readBools(o.optJSONArray("challengeClaimed"), s.challengeClaimed);
            readInts(o.optJSONArray("caughtCount"), s.caughtCount);
            readFloats(o.optJSONArray("bestWeight"), s.bestWeight);
            s.eqRod = clamp(o.optInt("eqRod", 0), 0, s.ownedRods.length - 1);
            s.eqReel = clamp(o.optInt("eqReel", 0), 0, s.ownedReels.length - 1);
            s.eqLine = clamp(o.optInt("eqLine", 0), 0, s.ownedLines.length - 1);
            s.eqBait = clamp(o.optInt("eqBait", 0), 0, s.ownedBaits.length - 1);
            if (!s.ownedRods[s.eqRod]) s.eqRod = 0;
            if (!s.ownedReels[s.eqReel]) s.eqReel = 0;
            if (!s.ownedLines[s.eqLine]) s.eqLine = 0;
            if (!s.ownedBaits[s.eqBait]) s.eqBait = 0;
            s.quality = clamp(o.optInt("quality", 1), 0, 2);
            s.musicVol = (float) o.optDouble("musicVol", 0.7);
            s.sfxVol = (float) o.optDouble("sfxVol", 0.8);
            s.ownedRods[0] = true; s.ownedReels[0] = true; s.ownedLines[0] = true; s.ownedBaits[0] = true;
            s.unlockedLocations[0] = true;
        } catch (Exception ignored) {
        }
        return s;
    }

    private static void readBools(JSONArray a, boolean[] dst) {
        if (a == null) return;
        for (int i = 0; i < dst.length && i < a.length(); i++) dst[i] = a.optBoolean(i, false);
    }

    private static void readInts(JSONArray a, int[] dst) {
        if (a == null) return;
        for (int i = 0; i < dst.length && i < a.length(); i++) dst[i] = a.optInt(i, 0);
    }

    private static void readFloats(JSONArray a, float[] dst) {
        if (a == null) return;
        for (int i = 0; i < dst.length && i < a.length(); i++) dst[i] = (float) a.optDouble(i, 0);
    }

    private static int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }

    public void save(Context ctx) {
        try {
            JSONObject o = new JSONObject();
            o.put("money", money);
            o.put("level", level);
            o.put("xp", xp);
            o.put("totalCaught", totalCaught);
            o.put("totalEarned", totalEarned);
            o.put("bestWeightOverall", bestWeightOverall);
            o.put("ownedRods", toArray(ownedRods));
            o.put("ownedReels", toArray(ownedReels));
            o.put("ownedLines", toArray(ownedLines));
            o.put("ownedBaits", toArray(ownedBaits));
            o.put("unlockedLocations", toArray(unlockedLocations));
            o.put("challengeClaimed", toArray(challengeClaimed));
            o.put("caughtCount", toArray(caughtCount));
            o.put("bestWeight", toArray(bestWeight));
            o.put("eqRod", eqRod);
            o.put("eqReel", eqReel);
            o.put("eqLine", eqLine);
            o.put("eqBait", eqBait);
            o.put("quality", quality);
            o.put("musicVol", musicVol);
            o.put("sfxVol", sfxVol);
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("data", o.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    private static JSONArray toArray(boolean[] a) {
        JSONArray r = new JSONArray();
        for (boolean b : a) {
            try { r.put(b); } catch (Exception ignored) {}
        }
        return r;
    }

    private static JSONArray toArray(int[] a) {
        JSONArray r = new JSONArray();
        for (int b : a) {
            try { r.put(b); } catch (Exception ignored) {}
        }
        return r;
    }

    private static JSONArray toArray(float[] a) {
        JSONArray r = new JSONArray();
        for (float b : a) {
            try { r.put(b); } catch (Exception ignored) {}
        }
        return r;
    }

    /** Adds xp and returns the number of new levels gained. */
    public int addXp(int amount) {
        xp += amount;
        int gained = 0;
        while (xp >= Definitions.xpForNextLevel(level)) {
            xp -= Definitions.xpForNextLevel(level);
            level++;
            gained++;
        }
        return gained;
    }

    public int legendaryCaught() {
        int n = 0;
        for (int i = 0; i < Definitions.FISH.length; i++) {
            if (Definitions.FISH[i].rarity == Definitions.RARITY_LEGENDARY) n += caughtCount[i];
        }
        return n;
    }

    /** Records a catch and returns the coins earned (already added to money). */
    public int recordCatch(int speciesId, float weightKg) {
        Definitions.FishSpecies sp = Definitions.FISH[speciesId];
        int value = Math.max(1, Math.round(weightKg * sp.valuePerKg));
        caughtCount[speciesId]++;
        if (weightKg > bestWeight[speciesId]) bestWeight[speciesId] = weightKg;
        totalCaught++;
        if (weightKg > bestWeightOverall) bestWeightOverall = weightKg;
        money += value;
        totalEarned += value;
        return value;
    }

    public boolean canBuyRod(int i) { return i == 0 ? ownedRods[0] : !ownedRods[i] && money >= Definitions.RODS[i].price; }
    public boolean canBuyReel(int i) { return i == 0 ? ownedReels[0] : !ownedReels[i] && money >= Definitions.REELS[i].price; }
    public boolean canBuyLine(int i) { return i == 0 ? ownedLines[0] : !ownedLines[i] && money >= Definitions.LINES[i].price; }
    public boolean canBuyBait(int i) { return i == 0 ? ownedBaits[0] : !ownedBaits[i] && money >= Definitions.BAITS[i].price; }

    public boolean buyRod(int i) { if (ownedRods[i] || money < Definitions.RODS[i].price) return false; money -= Definitions.RODS[i].price; ownedRods[i] = true; return true; }
    public boolean buyReel(int i) { if (ownedReels[i] || money < Definitions.REELS[i].price) return false; money -= Definitions.REELS[i].price; ownedReels[i] = true; return true; }
    public boolean buyLine(int i) { if (ownedLines[i] || money < Definitions.LINES[i].price) return false; money -= Definitions.LINES[i].price; ownedLines[i] = true; return true; }
    public boolean buyBait(int i) { if (ownedBaits[i] || money < Definitions.BAITS[i].price) return false; money -= Definitions.BAITS[i].price; ownedBaits[i] = true; return true; }

    public boolean unlockLocation(int i) {
        if (unlockedLocations[i] || level < Definitions.LOCATIONS[i].reqLevel || money < Definitions.LOCATIONS[i].price) return false;
        money -= Definitions.LOCATIONS[i].price;
        unlockedLocations[i] = true;
        return true;
    }

    public int challengeProgress(int id) {
        Definitions.ChallengeDef c = Definitions.CHALLENGES[id];
        switch (c.type) {
            case Definitions.CH_TOTAL: return Math.min(totalCaught, c.goal);
            case Definitions.CH_SPECIES: return Math.min(caughtCount[c.speciesId], c.goal);
            case Definitions.CH_WEIGHT: return bestWeightOverall >= c.param ? c.goal : 0;
            case Definitions.CH_LEGENDARY: return Math.min(legendaryCaught(), c.goal);
            case Definitions.CH_EARN: return (int) Math.min(totalEarned, c.goal);
            default: return 0;
        }
    }

    public boolean claimChallenge(int id) {
        Definitions.ChallengeDef c = Definitions.CHALLENGES[id];
        if (challengeClaimed[id] || challengeProgress(id) < c.goal) return false;
        challengeClaimed[id] = true;
        money += c.coins;
        totalEarned += c.coins;
        addXp(c.xp);
        return true;
    }
}
