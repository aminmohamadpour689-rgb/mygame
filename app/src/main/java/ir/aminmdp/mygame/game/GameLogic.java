package ir.aminmdp.mygame.game;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Session simulation: casting, fish AI, biting and the fish-fight model.
 * Runs on the GL thread. No OpenGL calls here.
 */
public class GameLogic {

    // session phases
    public static final int PH_IDLE = 0;
    public static final int PH_AIM = 1;
    public static final int PH_CAST = 2;
    public static final int PH_WAIT = 3;
    public static final int PH_BITE = 4;
    public static final int PH_FIGHT = 5;
    public static final int PH_CAUGHT = 6;
    public static final int PH_LOST = 7;
    public static final int PH_OVER = 8;

    // events
    public static final int EVT_CAST = 1;
    public static final int EVT_LAND = 2;
    public static final int EVT_NIBBLE = 3;
    public static final int EVT_BITE = 4;
    public static final int EVT_HOOK = 5;
    public static final int EVT_DASH = 6;
    public static final int EVT_CATCH = 7;
    public static final int EVT_LOST = 8;
    public static final int EVT_END = 9;
    public static final int EVT_TICK = 10;
    public static final int EVT_RETRIEVE = 11;

    // fish states
    public static final int FS_WANDER = 0;
    public static final int FS_APPROACH = 1;
    public static final int FS_NIBBLE = 2;
    public static final int FS_HOOKED = 3;
    public static final int FS_FLEE = 4;

    public static final float LAKE_R = 33f;
    public static final float FISH_R = 29f;
    public static final float DOCK_TIP_X = 0f, DOCK_TIP_Y = 0.8f, DOCK_TIP_Z = 6.5f;

    // player walk area on the wooden dock (dock top is at y = 0.72)
    public static final float DOCK_TOP_Y = 0.72f;
    public static final float DOCK_MIN_X = -1.05f, DOCK_MAX_X = 1.05f;
    public static final float DOCK_MIN_Z = 7.4f, DOCK_MAX_Z = 18.2f;
    public static final float PLAYER_START_X = 0f, PLAYER_START_Z = 15.6f;

    public static class Fish {
        public int species;
        public float x, y, z;
        public float vx, vy, vz;
        public float tx, ty, tz;
        public float speed;
        public float size;       // visual length in meters
        public float weightKg;
        public float phase, wiggle;
        public int state;
        public float timer;      // state timer
        public float turnTimer;
        public float yaw, pitch;
        public float jumpT = -1; // catch jump animation time, -1 = off
        public float jumpX, jumpY, jumpZ;
        public float spin;
        public float burst;      // short speed burst timer for lively species
    }

    public static class CatchInfo {
        public int species;
        public float weightKg;
        public int value;
        public int xp;
        public int levelUps;
        public int newLevel;
        public boolean newRecord;
    }

    public static class Summary {
        public int mode;
        public int location;
        public int caught;
        public int value;
        public int prize;
        public int xpBonus;
        public boolean challengeDone;
        public int challengeId;
        public float score;
    }

    public interface Listener {
        void onEvent(int type, Object data);
    }

    private Listener listener;
    public final Random rnd = new Random();

    public boolean active = false;
    public int mode = Definitions.MODE_FREE;
    public int location = 0;
    public int phase = PH_IDLE;
    public float phaseTime = 0f;
    public float timeLeft = 0f;
    public boolean timed = false;
    public int challengeId = -1;

    // player movement on the dock
    public float playerX = PLAYER_START_X, playerZ = PLAYER_START_Z;
    public float playerVX = 0f, playerVZ = 0f;
    public float playerYaw = 0f;          // 0 = facing the lake (-Z)
    public float walkPhase = 0f;
    public float walkAmt = 0f;
    public boolean moving = false;
    private float moveInX = 0f, moveInZ = 0f; // joystick vector, -1..1
    public float castOriginX = PLAYER_START_X, castOriginZ = PLAYER_START_Z;

    // aim / cast
    public float aimYaw = 0f;
    public float aimPower = 0f;
    public float aimStartX, aimStartY;
    public float bobberX = 0f, bobberY = 0f, bobberZ = -10f;
    public float castDur = 0.7f, castTime = 0f;
    public float castFromX, castFromY, castFromZ;
    public float castArc = 3f;
    public float bobberDip = 0f;
    public float bobberBob = 0f;

    // rod tip provided by the renderer each frame
    public float rodTipX = 0.7f, rodTipY = 2.9f, rodTipZ = 10f;
    public float rodBend = 0f;

    // waiting / bite
    public Fish target;
    public float biteWindow = 1f;
    public float biteMax = 1f;
    public float nibbleTime = 0f;

    // fight
    public float tension = 0f;
    public float fishDist = 12f;
    public float fishAngle = 0f;
    public float fishTurnDir = 1f;
    public float dashTimer = 1.2f;
    public float dashDur = 1f;
    public boolean dashActive = false;
    public float slackTimer = 0f;
    public float breakTimer = 0f;
    public float fightTime = 0f;
    public boolean reelHeld = false;
    public int hookedSpecies = -1;
    public float hookedWeightKg = 0f;
    public float hookedWeightNorm = 0f;
    public float strengthFactor = 1f;

    // catch display
    public float caughtT = 0f;
    public float lostT = 0f;
    public String lostReason = "";

    // session stats
    public int sessionCaught = 0;
    public int sessionValue = 0;
    public int sessionXp = 0;
    public CatchInfo lastCatch;
    public Summary summary;
    public int lastCaughtSpecies = -1;
    public float lastCaughtWeight = 0f;

    public final List<Fish> fish = new ArrayList<>();

    // cached equipment stats
    private float eqControl = 1f;
    private float eqReelSpeed = 1f;
    private float eqCastRange = 16f;
    private float eqHookFactor = 1f;
    private float pendingTargetX = 0f, pendingTargetZ = 0f;

    public GameLogic(Listener l) { this.listener = l; }

    public void setListener(Listener l) { this.listener = l; }

    private void emit(int type, Object data) {
        if (listener != null) listener.onEvent(type, data);
    }

    public static float waveY(float x, float z, float t) {
        return 0.10f * (float) Math.sin(x * 0.35f + t * 1.3f)
                + 0.08f * (float) Math.sin(z * 0.42f - t * 1.1f + x * 0.13f)
                + 0.05f * (float) Math.sin((x + z) * 0.8f + t * 1.7f);
    }

    // ------------------------------------------------------------------ session

    public void startSession(int mode, int location, int challengeId, GameState st) {
        this.mode = mode;
        this.location = location;
        this.challengeId = challengeId;
        this.active = true;
        this.phase = PH_IDLE;
        this.phaseTime = 0f;
        this.timed = (mode == Definitions.MODE_TOURNAMENT || mode == Definitions.MODE_CHALLENGE);
        this.timeLeft = mode == Definitions.MODE_TOURNAMENT ? 180f : (mode == Definitions.MODE_CHALLENGE ? 150f : 0f);
        this.sessionCaught = 0;
        this.sessionValue = 0;
        this.sessionXp = 0;
        this.target = null;
        this.lastCatch = null;
        this.summary = null;
        this.aimPower = 0f;
        this.aimYaw = 0f;
        this.lostT = 0f;
        this.lostReason = "";
        this.tension = 0f;
        this.reelHeld = false;
        this.bobberDip = 0f;
        this.playerX = PLAYER_START_X;
        this.playerZ = PLAYER_START_Z;
        this.playerVX = 0f;
        this.playerVZ = 0f;
        this.playerYaw = 0f;
        this.walkPhase = 0f;
        this.walkAmt = 0f;
        this.moving = false;
        this.moveInX = 0f;
        this.moveInZ = 0f;
        this.castOriginX = PLAYER_START_X;
        this.castOriginZ = PLAYER_START_Z;
        this.resetBobberReady();
        this.rodBend = 0f;
        this.hookedSpecies = -1;
        this.hookedWeightKg = 0f;
        this.lastCaughtSpecies = -1;
        loadEquipment(st);
        spawnSchool(st);
    }

    public void stopSession() {
        active = false;
        phase = PH_IDLE;
        target = null;
        fish.clear();
        reelHeld = false;
    }

    private void loadEquipment(GameState st) {
        Definitions.RodDef rod = Definitions.RODS[st.eqRod];
        Definitions.ReelDef reel = Definitions.REELS[st.eqReel];
        Definitions.LineDef line = Definitions.LINES[st.eqLine];
        eqControl = rod.control * reel.damping * line.strength;
        eqReelSpeed = reel.reelSpeed * rod.reelBonus;
        eqCastRange = rod.castRange;
        eqHookFactor = rod.hookFactor;
    }

    private void spawnSchool(GameState st) {
        fish.clear();
        Definitions.LocationDef loc = Definitions.LOCATIONS[location];
        int n = 12;
        for (int i = 0; i < n; i++) {
            int spId = loc.species[rnd.nextInt(loc.species.length)];
            Definitions.FishSpecies sp = Definitions.FISH[spId];
            if (sp.rarity >= Definitions.RARITY_LEGENDARY && i % 3 != 0) {
                // keep ambient legendaries rarer
                spId = loc.species[rnd.nextInt(loc.species.length)];
                sp = Definitions.FISH[spId];
            }
            Fish f = new Fish();
            f.species = spId;
            double a = rnd.nextDouble() * Math.PI * 2;
            double r = 6 + rnd.nextDouble() * (FISH_R - 8);
            f.x = (float) (Math.cos(a) * r);
            f.z = (float) (Math.sin(a) * r) - 3f;
            float depth = sp.depthMin + rnd.nextFloat() * (sp.depthMax - sp.depthMin);
            f.y = -Math.min(4.4f, depth);
            f.size = sp.visLen * (0.45f + rnd.nextFloat() * 0.4f);
            f.speed = sp.speed * (0.55f + rnd.nextFloat() * 0.4f);
            f.state = FS_WANDER;
            f.timer = 1f + rnd.nextFloat() * 4f;
            f.wiggle = 2f + rnd.nextFloat() * 3f;
            f.phase = rnd.nextFloat() * 6.28f;
            pickWanderTarget(f, sp);
            fish.add(f);
        }
    }

    private void pickWanderTarget(Fish f, Definitions.FishSpecies sp) {
        double a = rnd.nextDouble() * Math.PI * 2;
        double r = rnd.nextDouble() * FISH_R;
        f.tx = (float) (Math.cos(a) * r);
        f.tz = (float) (Math.sin(a) * r) - 3f;
        float depth = sp.depthMin + rnd.nextFloat() * (sp.depthMax - sp.depthMin);
        f.ty = -Math.min(4.4f, depth);
        f.turnTimer = 2.5f + rnd.nextFloat() * 4.5f;
    }

    /** Spawns a background school for the menu attract camera. */
    public void prepareMenuSchool(GameState st, int location) {
        this.location = location;
        this.active = false;
        this.phase = PH_IDLE;
        this.target = null;
        this.reelHeld = false;
        loadEquipment(st);
        spawnSchool(st);
    }

    public void updateMenuAmbient(float dt) {
        if (dt > 0.05f) dt = 0.05f;
        for (int i = 0; i < fish.size(); i++) updateAmbientFish(fish.get(i), dt, null);
    }

    // ------------------------------------------------------------------ input

    /** Joystick input from the UI thread (x = right, z = down; -1..1). */
    public void setMoveInput(float x, float z) {
        moveInX = clamp(x, -1f, 1f);
        moveInZ = clamp(z, -1f, 1f);
    }

    /** Clears all held inputs (used when the app pauses or a screen closes). */
    public void releaseInputs() {
        moveInX = 0f;
        moveInZ = 0f;
        reelHeld = false;
    }

    /** Touch down on the 3D view. Returns true if consumed. */
    public boolean onTouchDown(float x, float y) {
        if (!active) return false;
        if (phase == PH_IDLE) {
            releaseInputs();
            phase = PH_AIM;
            phaseTime = 0f;
            aimStartX = x;
            aimStartY = y;
            aimPower = 0f;
            aimYaw = 0f;
            return true;
        }
        if (phase == PH_BITE) {
            if (target != null) hookFish();
            else { phase = PH_IDLE; phaseTime = 0f; }
            return true;
        }
        if (phase == PH_WAIT) {
            // tap the water again to reel the line back in
            retrieveLine();
            return true;
        }
        return false;
    }

    public void onTouchMove(float x, float y, float w, float h) {
        if (!active || phase != PH_AIM) return;
        float dy = aimStartY - y;                 // drag up = power
        float dx = x - aimStartX;                 // drag sideways = aim
        aimPower = clamp(dy / (h * 0.30f), 0f, 1f);
        aimYaw = clamp(dx / (w * 0.32f), -1f, 1f) * 0.55f;
    }

    public void onTouchUp() {
        if (!active || phase != PH_AIM) return;
        if (aimPower > 0.06f) {
            startCast();
        } else {
            phase = PH_IDLE;
            phaseTime = 0f;
            aimPower = 0f;
            aimYaw = 0f;
            resetBobberReady();
        }
    }

    public void setReelHeld(boolean held) {
        reelHeld = held && active && phase == PH_FIGHT;
    }

    public float castDistance() {
        return 7f + aimPower * (eqCastRange - 7f);
    }

    /** Places the resting bobber in the water in front of the player. */
    private void resetBobberReady() {
        bobberX = playerX;
        bobberZ = Math.max(-6f, Math.min(4.0f, playerZ - 7f));
        bobberY = 0f;
        bobberDip = 0f;
    }

    /** Computes the bobber landing point for a cast, inside open water. */
    private void computeCastTarget(float yaw, float dist) {
        float dirX = (float) Math.sin(yaw), dirZ = -(float) Math.cos(yaw);
        float tx = playerX + dirX * dist;
        float tz = playerZ + dirZ * dist;
        // keep the bobber inside the fishable lake circle
        float r = (float) Math.sqrt(tx * tx + (tz + 3f) * (tz + 3f));
        if (r > FISH_R) {
            float k = FISH_R / r;
            tx *= k; tz = (tz + 3f) * k - 3f;
        }
        // never land on the dock planks
        if (tz > 4.2f && Math.abs(tx) < 2.8f) tz = 4.2f;
        pendingTargetX = tx;
        pendingTargetZ = tz;
    }

    private void startCast() {
        if (phase != PH_AIM) return;          // prevent duplicate casts
        releaseInputs();
        phase = PH_CAST;
        phaseTime = 0f;
        castTime = 0f;
        float dist = castDistance();
        castOriginX = playerX;
        castOriginZ = playerZ;
        computeCastTarget(aimYaw, dist);
        castFromX = rodTipX;
        castFromY = rodTipY;
        castFromZ = rodTipZ;
        bobberX = pendingTargetX;
        bobberZ = pendingTargetZ;
        bobberY = 0f;
        castDur = 0.55f + dist * 0.014f;
        castArc = 2.2f + aimPower * 3.5f;
        castTime = 0f;
        emit(EVT_CAST, aimPower);
    }

    /** Cancels a waiting cast and reels the bobber back in. */
    private void retrieveLine() {
        if (phase != PH_WAIT && phase != PH_BITE) return;
        if (target != null) {
            Definitions.FishSpecies sp = Definitions.FISH[target.species];
            target.state = FS_FLEE;
            target.turnTimer = 3f;
            target.tx = target.x + (target.x - bobberX) * 3f;
            target.tz = target.z + (target.z - bobberZ) * 3f;
            target.ty = -Math.min(3.5f, sp.depthMin + 1f);
            target = null;
        }
        resetBobberReady();
        rodBend = 0f;
        aimPower = 0f;
        aimYaw = 0f;
        phase = PH_IDLE;
        phaseTime = 0f;
        emit(EVT_RETRIEVE, null);
    }

    private void landCast(GameState st) {
        phase = PH_WAIT;
        phaseTime = 0f;
        bobberDip = 0f;
        rodBend = 0.15f;
        emit(EVT_LAND, null);
        int spId = chooseSpecies(st);
        Definitions.FishSpecies sp = Definitions.FISH[spId];
        Fish f = new Fish();
        f.species = spId;
        // spawn the interested fish a short distance away so the wait stays snappy
        double a = rnd.nextDouble() * Math.PI * 2;
        float fx = bobberX + (float) Math.cos(a) * 4.5f;
        float fz = bobberZ + (float) Math.sin(a) * 4.5f;
        float fr = (float) Math.sqrt(fx * fx + (fz + 3f) * (fz + 3f));
        if (fr > FISH_R) { float k = FISH_R / fr; fx *= k; fz = (fz + 3f) * k - 3f; }
        f.x = fx;
        f.z = fz;
        f.y = -Math.max(1.4f, sp.depthMin + 0.5f);
        // weight: skewed toward lighter fish, slightly bigger in tournaments
        float t = (float) Math.pow(rnd.nextFloat(), mode == Definitions.MODE_TOURNAMENT ? 1.6f : 2.0f);
        f.weightKg = sp.minKg + (sp.maxKg - sp.minKg) * t;
        float wn = (sp.maxKg > sp.minKg) ? (f.weightKg - sp.minKg) / (sp.maxKg - sp.minKg) : 0.5f;
        f.size = sp.visLen * (0.55f + 0.5f * (float) Math.sqrt(wn));
        f.speed = sp.speed * (0.9f + 0.25f * wn);
        f.state = FS_APPROACH;
        f.timer = 0f;
        f.wiggle = 4f + rnd.nextFloat() * 3f;
        f.phase = rnd.nextFloat() * 6.28f;
        // keep the school bounded: drop the oldest idle fish before adding a new one
        if (fish.size() >= 18) {
            for (int i = 0; i < fish.size(); i++) {
                Fish old = fish.get(i);
                if (old != target && (old.state == FS_WANDER || old.state == FS_FLEE)) {
                    fish.remove(i);
                    break;
                }
            }
        }
        fish.add(f);
        target = f;
        nibbleTime = 1.0f + rnd.nextFloat() * 1.2f;
    }

    private static float clamp(float v, float lo, float hi) { return v < lo ? lo : (v > hi ? hi : v); }

    private int chooseSpecies(GameState st) {
        Definitions.LocationDef loc = Definitions.LOCATIONS[location];
        int bait = st.eqBait;
        float[] w = new float[loc.species.length];
        float total = 0f;
        for (int i = 0; i < loc.species.length; i++) {
            int id = loc.species[i];
            Definitions.FishSpecies sp = Definitions.FISH[id];
            float base = Definitions.RARITY_WEIGHT[sp.rarity];
            if (mode == Definitions.MODE_RARE) {
                base = sp.rarity == Definitions.RARITY_LEGENDARY ? 34f : sp.rarity == Definitions.RARITY_RARE ? 100f
                        : sp.rarity == Definitions.RARITY_UNCOMMON ? 8f : 0f;
            }
            if (sp.rarity == Definitions.RARITY_LEGENDARY) {
                int need = mode == Definitions.MODE_RARE ? 5 : 6;
                if (st.level < need) base = 0f;
            }
            float aff = sp.preferredBait == bait ? 2.6f : 0.5f;
            if (sp.rarity >= Definitions.RARITY_RARE) aff *= Definitions.BAITS[bait].rareBoost;
            // challenge mode: help the player find the target species
            if (mode == Definitions.MODE_CHALLENGE && challengeId >= 0) {
                Definitions.ChallengeDef ch = Definitions.CHALLENGES[challengeId];
                if (ch.type == Definitions.CH_SPECIES && ch.speciesId == id) aff *= 2.2f;
                if (ch.type == Definitions.CH_LEGENDARY && sp.rarity == Definitions.RARITY_LEGENDARY) aff *= 4f;
                if (ch.type == Definitions.CH_WEIGHT && wnMax(sp) >= ch.param) aff *= 1.6f;
            }
            w[i] = base * aff;
            total += w[i];
        }
        if (total <= 0) return loc.species[0];
        float pick = rnd.nextFloat() * total;
        for (int i = 0; i < loc.species.length; i++) {
            pick -= w[i];
            if (pick <= 0) return loc.species[i];
        }
        return loc.species[loc.species.length - 1];
    }

    private float wnMax(Definitions.FishSpecies sp) { return sp.maxKg; }

    private void hookFish() {
        if (target == null || phase != PH_BITE) return;
        Definitions.FishSpecies sp = Definitions.FISH[target.species];
        phase = PH_FIGHT;
        phaseTime = 0f;
        fightTime = 0f;
        hookedSpecies = target.species;
        hookedWeightKg = target.weightKg;
        hookedWeightNorm = (sp.maxKg > sp.minKg) ? (target.weightKg - sp.minKg) / (sp.maxKg - sp.minKg) : 0.5f;
        strengthFactor = sp.strength * (0.78f + 0.42f * hookedWeightNorm);
        tension = 40f;
        float oDist = (float) Math.sqrt((bobberX - castOriginX) * (bobberX - castOriginX) + (bobberZ - castOriginZ) * (bobberZ - castOriginZ));
        fishDist = Math.max(5f, Math.min(40f, oDist));
        fishAngle = clamp((float) Math.atan2(bobberX - castOriginX, -(bobberZ - castOriginZ)), -1.0f, 1.0f);
        fishTurnDir = rnd.nextBoolean() ? 1f : -1f;
        dashActive = false;
        dashTimer = 1.0f + rnd.nextFloat() * 0.5f;
        slackTimer = 0f;
        breakTimer = 0f;
        bobberDip = 0f;
        target.state = FS_HOOKED;
        emit(EVT_HOOK, target.species);
    }

    // ------------------------------------------------------------------ update

    public void update(float dt, GameState st) {
        if (!active) return;
        if (dt > 0.05f) dt = 0.05f;
        phaseTime += dt;
        updatePlayer(dt);

        // ambient school keeps swimming
        for (int i = 0; i < fish.size(); i++) {
            Fish f = fish.get(i);
            if (f == target && (phase == PH_WAIT || phase == PH_BITE || phase == PH_FIGHT || phase == PH_CAUGHT)) continue;
            updateAmbientFish(f, dt, st);
        }

        switch (phase) {
            case PH_AIM:
                // show a live preview of where the bobber will land
                if (aimPower > 0.02f) {
                    computeCastTarget(aimYaw, castDistance());
                    bobberX = pendingTargetX;
                    bobberZ = pendingTargetZ;
                } else {
                    resetBobberReady();
                }
                break;
            case PH_CAST:
                castTime += dt;
                if (castTime >= castDur) {
                    bobberY = 0f;
                    landCast(st);
                }
                break;
            case PH_WAIT:
                updateApproach(dt);
                break;
            case PH_BITE:
                updateBite(dt);
                break;
            case PH_FIGHT:
                updateFight(dt, st);
                break;
            case PH_CAUGHT:
                updateCaught(dt, st);
                break;
            case PH_LOST:
                lostT += dt;
                if (lostT > 1.5f) {
                    phase = PH_IDLE;
                    phaseTime = 0f;
                    aimPower = 0f;
                    aimYaw = 0f;
                    rodBend = 0f;
                    resetBobberReady();
                }
                break;
            case PH_IDLE:
            default:
                bobberDip *= Math.max(0f, 1f - dt * 5f);
                break;
        }

        if (timed && phase != PH_OVER) {
            timeLeft -= dt;
            if (timeLeft <= 0f) {
                timeLeft = 0f;
                endSession(st, true);
            }
        }
    }

    /** Moves the player on the dock with smooth acceleration and bounded walk area. */
    private void updatePlayer(float dt) {
        if (phase != PH_IDLE) {
            moveInX = 0f;
            moveInZ = 0f;
        }
        float inX = moveInX, inZ = moveInZ;
        float mag = (float) Math.sqrt(inX * inX + inZ * inZ);
        if (mag > 1f) { inX /= mag; inZ /= mag; mag = 1f; }
        moving = mag > 0.08f;
        float speed = 3.3f;
        float k = 1f - (float) Math.exp(-10f * dt);
        playerVX += (inX * speed - playerVX) * k;
        playerVZ += (inZ * speed - playerVZ) * k;
        playerX += playerVX * dt;
        playerZ += playerVZ * dt;
        // clamp to the walkable dock area
        if (playerX < DOCK_MIN_X) { playerX = DOCK_MIN_X; playerVX = 0f; }
        if (playerX > DOCK_MAX_X) { playerX = DOCK_MAX_X; playerVX = 0f; }
        if (playerZ < DOCK_MIN_Z) { playerZ = DOCK_MIN_Z; playerVZ = 0f; }
        if (playerZ > DOCK_MAX_Z) { playerZ = DOCK_MAX_Z; playerVZ = 0f; }
        float hs = (float) Math.sqrt(playerVX * playerVX + playerVZ * playerVZ);
        if (hs > 0.08f) {
            float targetYaw = (float) Math.atan2(playerVX, -playerVZ);
            float d = targetYaw - playerYaw;
            d = (float) Math.atan2(Math.sin(d), Math.cos(d));
            playerYaw += d * Math.min(1f, dt * 10f);
        }
        walkAmt += ((moving ? 1f : 0f) - walkAmt) * Math.min(1f, dt * 8f);
        walkPhase += dt * (5f + hs * 1.8f) * walkAmt;
    }

    private void updateAmbientFish(Fish f, float dt, GameState st) {
        Definitions.FishSpecies sp = Definitions.FISH[f.species];
        f.phase += dt * f.wiggle;
        // lively species make short speed bursts
        if (f.burst > 0f) f.burst = Math.max(0f, f.burst - dt);
        else if (f.state == FS_WANDER && sp.speed > 1.5f && rnd.nextFloat() < dt * 0.12f) f.burst = 1.2f;
        if (f.state == FS_FLEE) {
            f.turnTimer -= dt;
            if (f.turnTimer <= 0) {
                f.state = FS_WANDER;
                f.turnTimer = 2f;
                pickWanderTarget(f, sp);
            }
        } else {
            f.turnTimer -= dt;
            if (f.turnTimer <= 0) pickWanderTarget(f, sp);
            // gentle vertical drifting so fish do not sit at one depth
            if (f.state == FS_WANDER) {
                float drift = (float) Math.sin(f.phase * 0.35f + f.wiggle) * 0.35f;
                f.ty = clamp(f.ty + drift * dt, -Math.min(4.4f, sp.depthMax), -Math.min(4.4f, sp.depthMin));
            }
        }
        float oldSpeed = f.speed;
        if (f.burst > 0f) f.speed *= 1.45f;
        steer(f, dt, 1.6f, sp);
        f.speed = oldSpeed;
    }

    /** Move a fish toward its target point with smooth steering. */
    private void steer(Fish f, float dt, float steerK, Definitions.FishSpecies sp) {
        float dx = f.tx - f.x, dy = f.ty - f.y, dz = f.tz - f.z;
        float dist = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (dist < 0.6f && f.state == FS_WANDER) {
            pickWanderTarget(f, sp);
            return;
        }
        float inv = dist > 1e-4f ? 1f / dist : 0f;
        float desiredVx = dx * inv * f.speed, desiredVy = dy * inv * f.speed * 0.6f, desiredVz = dz * inv * f.speed;
        float k = 1f - (float) Math.exp(-steerK * dt);
        f.vx += (desiredVx - f.vx) * k;
        f.vy += (desiredVy - f.vy) * k;
        f.vz += (desiredVz - f.vz) * k;
        f.x += f.vx * dt;
        f.y += f.vy * dt;
        f.z += f.vz * dt;
        // keep inside bounds
        float rr = (float) Math.sqrt(f.x * f.x + (f.z + 3f) * (f.z + 3f));
        if (rr > FISH_R) {
            float kk = FISH_R / rr;
            f.x *= kk;
            f.z = (f.z + 3f) * kk - 3f;
            pickWanderTarget(f, sp);
        }
        if (f.y > -0.45f) f.y = -0.45f;
        if (f.y < -4.6f) f.y = -4.6f;
        updateHeading(f, dt);
    }

    private void updateHeading(Fish f, float dt) {
        float hs = (float) Math.sqrt(f.vx * f.vx + f.vz * f.vz);
        if (hs > 0.05f) {
            float targetYaw = (float) Math.atan2(-f.vz, f.vx);
            float d = targetYaw - f.yaw;
            while (d > Math.PI) d -= Math.PI * 2;
            while (d < -Math.PI) d += Math.PI * 2;
            f.yaw += d * Math.min(1f, dt * 5f);
            float targetPitch = (float) Math.atan2(f.vy, hs);
            f.pitch += (targetPitch - f.pitch) * Math.min(1f, dt * 4f);
        }
    }

    private void updateApproach(float dt) {
        if (target == null) { phase = PH_IDLE; return; }
        Definitions.FishSpecies sp = Definitions.FISH[target.species];
        target.phase += dt * target.wiggle;
        if (target.state == FS_APPROACH) {
            target.tx = bobberX;
            target.tz = bobberZ;
            target.ty = -Math.min(3f, sp.depthMin + 0.6f);
            steer(target, dt, 2.2f, sp);
            float hx = target.x - bobberX, hz = target.z - bobberZ;
            if (hx * hx + hz * hz < 1.6f * 1.6f) {
                target.state = FS_NIBBLE;
                target.timer = nibbleTime;
                emit(EVT_NIBBLE, sp.name);
            }
        } else if (target.state == FS_NIBBLE) {
            target.timer -= dt;
            // circle near the bait
            double a = phaseTime * 1.8 + target.phase * 0.05f;
            target.tx = bobberX + (float) Math.cos(a) * 1.1f;
            target.tz = bobberZ + (float) Math.sin(a) * 1.1f;
            target.ty = -0.75f;
            steer(target, dt, 2.4f, sp);
            // small bobber dips during nibbles
            bobberDip = Math.max(bobberDip, 0.06f + 0.05f * (float) Math.sin(phaseTime * 9f));
            if (target.timer <= 0f) {
                // real bite
                target.state = FS_HOOKED;
                phase = PH_BITE;
                phaseTime = 0f;
                biteMax = 2.0f * eqHookFactor;
                biteWindow = biteMax;
                bobberDip = 0.28f;
                emit(EVT_BITE, sp.name);
            }
        }
    }

    private void updateBite(float dt) {
        biteWindow -= dt;
        bobberDip = 0.26f + 0.05f * (float) Math.sin(phaseTime * 22f);
        if (target != null) {
            Definitions.FishSpecies sp = Definitions.FISH[target.species];
            target.phase += dt * target.wiggle * 1.3f;
            target.tx = bobberX;
            target.tz = bobberZ;
            target.ty = -0.55f;
            steer(target, dt, 3f, sp);
        }
        if (biteWindow <= 0f) {
            // missed
            if (target != null) {
                target.state = FS_FLEE;
                target.turnTimer = 3f;
                target.tx = target.x + (target.x - bobberX) * 3f;
                target.tz = target.z + (target.z - bobberZ) * 3f;
                target.ty = -3.5f;
            }
            target = null;
            bobberDip = 0f;
            lostReason = "Too late! The fish spat the bait.";
            lostT = 0f;
            phase = PH_LOST;
            phaseTime = 0f;
            emit(EVT_LOST, lostReason);
        }
    }

    private void updateFight(float dt, GameState st) {
        if (target == null) { phase = PH_IDLE; return; }
        Definitions.FishSpecies sp = Definitions.FISH[target.species];
        fightTime += dt;
        target.phase += dt * target.wiggle * (dashActive ? 2.2f : 1.4f);

        // fish behaviour: calm swim vs. dash (stronger fish dash sooner and longer)
        dashTimer -= dt;
        if (dashTimer <= 0f) {
            if (dashActive) {
                dashActive = false;
                dashTimer = Math.max(0.55f, 2.2f - 0.45f * strengthFactor) + rnd.nextFloat() * 1.1f;
            } else {
                dashActive = true;
                dashDur = 0.7f + 0.5f * hookedWeightNorm + rnd.nextFloat() * 0.4f;
                dashTimer = dashDur;
                fishTurnDir = rnd.nextBoolean() ? 1f : -1f;
                emit(EVT_DASH, sp.name);
            }
        }
        float S = strengthFactor;

        // lateral angle of the fish from the dock
        float angSpeed = (dashActive ? 0.85f : 0.22f) * fishTurnDir / (1f + fishDist * 0.04f);
        fishAngle += angSpeed * dt;
        if (fishAngle > 1.05f) { fishAngle = 1.05f; fishTurnDir = -1f; }
        if (fishAngle < -1.05f) { fishAngle = -1.05f; fishTurnDir = 1f; }
        if (rnd.nextFloat() < dt * 0.25f) fishTurnDir = -fishTurnDir;

        // line length
        if (reelHeld) {
            if (dashActive) {
                fishDist -= eqReelSpeed * 0.16f * dt;
            } else {
                fishDist -= eqReelSpeed * 1.15f / (0.65f + 0.35f * S) * dt;
            }
        } else {
            fishDist += (dashActive ? S * 0.80f : S * 0.15f) * dt;
        }
        if (fishDist < 2.6f) fishDist = 2.6f;
        if (fishDist > 46f) fishDist = 46f;

        // tension
        if (reelHeld) {
            float rate = (dashActive ? (30f + 22f * S) : (8f + 12f * S)) / eqControl;
            tension += rate * dt;
        } else {
            float decay = dashActive ? 22f : 34f;
            tension -= decay * dt;
        }
        tension = clamp(tension, 0f, 112f);

        // break / slack
        if (tension >= 100f) {
            breakTimer += dt;
            if (breakTimer > 0.65f) {
                loseFish("The line snapped! Use a stronger line or release the reel during dashes.");
                return;
            }
        } else {
            breakTimer = Math.max(0f, breakTimer - dt * 0.6f);
        }
        if (tension < 7f && fishDist > 3f) {
            slackTimer += dt;
            if (slackTimer > 4.2f) {
                loseFish("The line went slack and the fish shook the hook free.");
                return;
            }
        } else {
            slackTimer = Math.max(0f, slackTimer - dt);
        }

        // place the fish at the end of the line, clamped to the lake
        float px = castOriginX + (float) Math.sin(fishAngle) * fishDist;
        float pz = castOriginZ - (float) Math.cos(fishAngle) * fishDist;
        float pr = (float) Math.sqrt(px * px + (pz + 3f) * (pz + 3f));
        if (pr > FISH_R) { float kk = FISH_R / pr; px *= kk; pz = (pz + 3f) * kk - 3f; }
        float k = 1f - (float) Math.exp(-10f * dt);
        float oldX = target.x, oldZ = target.z;
        target.x += (px - target.x) * k;
        target.z += (pz - target.z) * k;
        target.y += (-0.30f + waveY(target.x, target.z, bobberBob) - target.y) * k;
        if (dt > 0.0001f) {
            target.vx = (target.x - oldX) / dt;
            target.vz = (target.z - oldZ) / dt;
            target.vy = 0;
        }
        if (Math.abs(target.vx) + Math.abs(target.vz) > 0.1f) updateHeading(target, dt);
        bobberDip = 0.18f;
        rodBend = clamp(0.35f + tension / 140f + (dashActive ? 0.25f : 0f), 0f, 1f);

        // caught?
        if (fishDist <= 2.85f) {
            catchFish(st);
        }
    }

    private void loseFish(String reason) {
        if (target != null) {
            target.state = FS_FLEE;
            target.turnTimer = 4f;
            target.tx = target.x + (target.x - castOriginX) * 2f;
            target.tz = target.z + (target.z - castOriginZ) * 2f;
            target.ty = -3.5f;
        }
        target = null;
        tension = 0f;
        reelHeld = false;
        bobberDip = 0f;
        rodBend = 0f;
        lostReason = reason;
        lostT = 0f;
        phase = PH_LOST;
        phaseTime = 0f;
        emit(EVT_LOST, reason);
    }

    private void catchFish(GameState st) {
        if (target == null) return;
        int speciesId = target.species;
        hookedSpecies = speciesId;
        Definitions.FishSpecies sp = Definitions.FISH[speciesId];
        float weight = Math.round(hookedWeightKg * 100f) / 100f;
        boolean record = weight > st.bestWeight[speciesId];
        int value = st.recordCatch(speciesId, weight);
        int xp = 15 + Math.round(weight * 2.5f) + sp.rarity * 30;
        int oldLevel = st.level;
        st.addXp(xp);
        int ups = st.level - oldLevel;
        sessionCaught++;
        sessionValue += value;
        sessionXp += xp;

        CatchInfo info = new CatchInfo();
        info.species = speciesId;
        info.weightKg = weight;
        info.value = value;
        info.xp = xp;
        info.levelUps = ups;
        info.newLevel = st.level;
        info.newRecord = record;
        lastCatch = info;
        lastCaughtSpecies = speciesId;
        lastCaughtWeight = weight;

        phase = PH_CAUGHT;
        phaseTime = 0f;
        caughtT = 0f;
        tension = 0f;
        reelHeld = false;
        bobberDip = 0f;
        rodBend = 0.2f;
        target.jumpT = 0f;
        target.jumpX = target.x;
        target.jumpY = target.y;
        target.jumpZ = target.z;
        emit(EVT_CATCH, info);
    }

    private void updateCaught(float dt, GameState st) {
        caughtT += dt;
        rodBend = Math.max(0f, rodBend - dt * 0.8f);
        if (target != null) {
            float T = 1.7f;
            float u = Math.min(1f, caughtT / T);
            float endX = playerX + 0.45f, endY = 1.55f, endZ = playerZ - 0.75f;
            target.x = target.jumpX + (endX - target.jumpX) * u;
            target.z = target.jumpZ + (endZ - target.jumpZ) * u;
            target.y = target.jumpY + (endY - target.jumpY) * u + (float) Math.sin(Math.PI * u) * 2.6f;
            target.spin += dt * (5f + 8f * (1f - u));
            target.phase += dt * 14f;
        }
        if (caughtT >= 1.75f) {
            if (target != null) {
                fish.remove(target);
                target = null;
            }
            // finish a challenge as soon as its goal is met instead of waiting out the timer
            if (mode == Definitions.MODE_CHALLENGE && challengeId >= 0 && !st.challengeClaimed[challengeId]) {
                Definitions.ChallengeDef ch = Definitions.CHALLENGES[challengeId];
                if (st.challengeProgress(challengeId) >= ch.goal) {
                    endSession(st, false);
                    return;
                }
            }
            phase = PH_IDLE;
            phaseTime = 0f;
            aimPower = 0f;
            aimYaw = 0f;
            resetBobberReady();
        }
    }

    // ------------------------------------------------------------------ session end

    public void endSession(GameState st, boolean timeUp) {
        if (!active) return;
        Summary s = new Summary();
        s.mode = mode;
        s.location = location;
        s.caught = sessionCaught;
        s.value = sessionValue;
        s.score = sessionValue;
        s.prize = 0;
        s.xpBonus = 0;
        s.challengeId = challengeId;

        if (mode == Definitions.MODE_TOURNAMENT) {
            if (sessionValue >= 900) s.prize = 500;
            else if (sessionValue >= 500) s.prize = 250;
            else if (sessionValue >= 250) s.prize = 100;
            s.xpBonus = 30;
        } else if (mode == Definitions.MODE_CHALLENGE && challengeId >= 0) {
            Definitions.ChallengeDef c = Definitions.CHALLENGES[challengeId];
            s.challengeDone = st.challengeProgress(challengeId) >= c.goal && !st.challengeClaimed[challengeId];
            if (s.challengeDone) {
                s.prize = c.coins;
                s.xpBonus = c.xp;
                st.challengeClaimed[challengeId] = true;
                st.totalEarned += c.coins;
            }
        }
        if (s.prize > 0) st.money += s.prize;
        if (s.xpBonus > 0) st.addXp(s.xpBonus);
        summary = s;
        active = false;
        phase = PH_OVER;
        reelHeld = false;
        emit(EVT_END, s);
    }

    // ------------------------------------------------------------------ info helpers

    /** Hint text for the HUD. */
    public String hint() {
        switch (phase) {
            case PH_IDLE: return "Move with the stick. Drag up on the water to charge a cast.";
            case PH_AIM: return "Drag sideways to aim. Release to cast.";
            case PH_CAST: return "Casting...";
            case PH_WAIT: return "Wait for a bite. Tap the water to reel in.";
            case PH_BITE: return "BITE! Tap the water to hook the fish!";
            case PH_FIGHT:
                if (dashActive) return "Fish is pulling! Let go of REEL to lower tension!";
                if (tension > 88f) return "Tension is too high! Release REEL!";
                if (tension < 18f) return "Reel in to take up the slack!";
                return "Hold REEL to pull in. Release when the fish dashes.";
            case PH_CAUGHT: return "Catch!";
            case PH_LOST: return lostReason;
            default: return "";
        }
    }

    public float hookedWeightDisplay() { return hookedWeightKg; }

    public int fightTensionPercent() { return Math.round(tension); }

    public float fightProgress() {
        // 0 = far, 1 = at the dock
        return clamp(1f - (fishDist - 2.85f) / 15f, 0f, 1f);
    }
}
