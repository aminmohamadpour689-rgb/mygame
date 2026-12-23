package ir.aminmdp.mygame.game;

/** All static game content: fish species, equipment, baits, locations, challenges. */
public final class Definitions {

    private Definitions() {}

    public static final int RARITY_COMMON = 0;
    public static final int RARITY_UNCOMMON = 1;
    public static final int RARITY_RARE = 2;
    public static final int RARITY_LEGENDARY = 3;
    public static final String[] RARITY_NAMES = {"Common", "Uncommon", "Rare", "Legendary"};
    public static final float[] RARITY_WEIGHT = {100f, 50f, 16f, 4f};
    // Colors for rarity labels
    public static final int[] RARITY_COLORS = {0xFFB8C7D9, 0xFF6FD98F, 0xFF4FA8FF, 0xFFFFC53D};

    public static final int MODE_FREE = 0;
    public static final int MODE_TOURNAMENT = 1;
    public static final int MODE_RARE = 2;
    public static final int MODE_CHALLENGE = 3;
    public static final String[] MODE_NAMES = {"Free Fishing", "Tournament", "Rare Fish Hunt", "Challenge"};
    public static final String[] MODE_DESCS = {
            "Relax and fish without a time limit.",
            "Catch the highest total value in 3 minutes.",
            "Target rare and legendary species.",
            "Complete a chosen challenge before the time ends."
    };

    public static final int WEATHER_SUNNY = 0;
    public static final int WEATHER_CLOUDY = 1;
    public static final int WEATHER_RAIN = 2;

    public static class FishSpecies {
        public String name;
        public int rarity;
        public float minKg, maxKg;
        public float speed;        // swimming speed m/s
        public float strength;     // fight resistance
        public int preferredBait;
        public float depthMin, depthMax;
        public float valuePerKg;
        public float visLen;       // visual length at full size (m)
        public float[] back, belly, fin, stripe;
        public float stripeAmt;
        public String desc;
    }

    public static class BaitDef {
        public String name;
        public int price;
        public float rareBoost;
        public String desc;
    }

    public static class RodDef {
        public String name;
        public int price;
        public float castRange;  // max cast distance in meters
        public float control;    // tension resistance multiplier
        public float hookFactor; // bite window multiplier
        public float reelBonus;  // reel speed multiplier
        public float[] color;
    }

    public static class ReelDef {
        public String name;
        public int price;
        public float reelSpeed;
        public float damping;    // tension resistance multiplier
    }

    public static class LineDef {
        public String name;
        public int price;
        public float strength;   // tension resistance multiplier
    }

    public static class LocationDef {
        public String name;
        public int price;
        public int reqLevel;
        public int[] species;
        public int weatherDefault;
        public boolean night;
        public float snow;        // 0..1
        public float mountain;    // mountain scale
        public float trees;       // tree density
        public float[] waterDeep, waterShallow, groundA, groundB, rock, fog;
        public String desc;
    }

    public static final int CH_TOTAL = 0, CH_SPECIES = 1, CH_WEIGHT = 2, CH_LEGENDARY = 3, CH_EARN = 4;

    public static class ChallengeDef {
        public String name;
        public int type;
        public int speciesId;
        public int goal;
        public float param;
        public int coins, xp;
    }

    public static final FishSpecies[] FISH = new FishSpecies[16];
    public static final BaitDef[] BAITS = new BaitDef[7];
    public static final RodDef[] RODS = new RodDef[5];
    public static final ReelDef[] REELS = new ReelDef[5];
    public static final LineDef[] LINES = new LineDef[5];
    public static final LocationDef[] LOCATIONS = new LocationDef[6];
    public static final ChallengeDef[] CHALLENGES = new ChallengeDef[8];

    private static FishSpecies fish(int id, String name, int rarity, float minKg, float maxKg, float speed, float strength,
                                    int bait, float depthMin, float depthMax, float value, float visLen,
                                    float[] back, float[] belly, float[] fin, float[] stripe, float stripeAmt, String desc) {
        FishSpecies s = new FishSpecies();
        s.name = name; s.rarity = rarity; s.minKg = minKg; s.maxKg = maxKg; s.speed = speed; s.strength = strength;
        s.preferredBait = bait; s.depthMin = depthMin; s.depthMax = depthMax; s.valuePerKg = value;
        s.visLen = visLen; s.back = back; s.belly = belly; s.fin = fin; s.stripe = stripe; s.stripeAmt = stripeAmt;
        s.desc = desc;
        FISH[id] = s;
        return s;
    }

    static {
        fish(0, "Rainbow Trout", RARITY_UNCOMMON, 0.3f, 2.6f, 1.6f, 1.0f, 0, 1.0f, 3.0f, 16, 0.62f,
                c(0.30f, 0.42f, 0.30f), c(0.88f, 0.90f, 0.88f), c(0.55f, 0.50f, 0.35f), c(0.88f, 0.35f, 0.42f), 0.55f,
                "A lively fighter with a pink side stripe. Prefers worms.");
        fish(1, "Common Carp", RARITY_COMMON, 1.0f, 12f, 1.0f, 1.25f, 1, 1.5f, 3.4f, 6, 0.95f,
                c(0.48f, 0.36f, 0.18f), c(0.82f, 0.72f, 0.48f), c(0.42f, 0.30f, 0.14f), c(0.30f, 0.22f, 0.10f), 0.12f,
                "Heavy and stubborn bottom feeder. Loves corn.");
        fish(2, "Northern Pike", RARITY_RARE, 2.0f, 14f, 2.2f, 1.6f, 3, 1.8f, 3.8f, 13, 1.15f,
                c(0.20f, 0.36f, 0.16f), c(0.72f, 0.78f, 0.55f), c(0.45f, 0.35f, 0.15f), c(0.55f, 0.65f, 0.30f), 0.5f,
                "An ambush predator that dashes fast. Chases a spoon lure.");
        fish(3, "Catfish", RARITY_UNCOMMON, 2.0f, 25f, 0.8f, 1.5f, 0, 2.8f, 4.0f, 7, 1.30f,
                c(0.22f, 0.24f, 0.27f), c(0.62f, 0.62f, 0.58f), c(0.18f, 0.18f, 0.20f), c(0.15f, 0.15f, 0.15f), 0f,
                "A deep-water giant with great weight. Eats worms.");
        fish(4, "Salmon", RARITY_RARE, 2.0f, 10f, 1.8f, 1.4f, 4, 2.2f, 4.0f, 18, 0.92f,
                c(0.62f, 0.25f, 0.20f), c(0.90f, 0.68f, 0.60f), c(0.50f, 0.22f, 0.18f), c(0.30f, 0.15f, 0.12f), 0f,
                "Strong and fast. Prefers shrimp.");
        fish(5, "Goldfish", RARITY_COMMON, 0.05f, 0.45f, 0.7f, 0.3f, 2, 0.5f, 1.6f, 40, 0.28f,
                c(0.95f, 0.45f, 0.05f), c(1.00f, 0.72f, 0.25f), c(1.00f, 0.55f, 0.12f), c(0.9f, 0.35f, 0.05f), 0f,
                "Small but very valuable. Nibbles bread near the shore.");
        fish(6, "Perch", RARITY_COMMON, 0.15f, 1.3f, 1.3f, 0.7f, 0, 1.0f, 3.0f, 10, 0.36f,
                c(0.45f, 0.50f, 0.15f), c(0.88f, 0.85f, 0.55f), c(0.85f, 0.35f, 0.12f), c(0.15f, 0.20f, 0.08f), 0.6f,
                "Striped and quick. A good starter fish for worms.");
        fish(7, "Whitefish", RARITY_COMMON, 0.3f, 2.2f, 1.2f, 0.8f, 1, 1.5f, 3.4f, 11, 0.45f,
                c(0.50f, 0.58f, 0.62f), c(0.92f, 0.94f, 0.94f), c(0.65f, 0.68f, 0.70f), c(0.4f, 0.45f, 0.5f), 0f,
                "Silver lake fish. Likes corn.");
        fish(8, "Largemouth Bass", RARITY_UNCOMMON, 0.5f, 5.5f, 1.5f, 1.1f, 3, 1.4f, 3.2f, 14, 0.55f,
                c(0.25f, 0.42f, 0.20f), c(0.82f, 0.86f, 0.66f), c(0.30f, 0.38f, 0.20f), c(0.12f, 0.22f, 0.10f), 0.35f,
                "Jumps when hooked. Goes for a spoon lure.");
        fish(9, "Tuna", RARITY_RARE, 6f, 70f, 2.6f, 1.9f, 4, 3.0f, 4.5f, 17, 1.50f,
                c(0.10f, 0.22f, 0.45f), c(0.80f, 0.85f, 0.90f), c(0.30f, 0.42f, 0.55f), c(0.2f, 0.3f, 0.5f), 0f,
                "Ocean speedster. Strong runs that test your line. Prefers shrimp.");
        fish(10, "Golden Sturgeon", RARITY_LEGENDARY, 12f, 95f, 1.4f, 2.2f, 6, 3.0f, 4.5f, 42, 2.10f,
                c(0.55f, 0.48f, 0.25f), c(0.92f, 0.85f, 0.55f), c(0.80f, 0.65f, 0.25f), c(0.95f, 0.80f, 0.30f), 0.15f,
                "A living fossil plated in gold. Only bites fish roe.");
        fish(11, "Moonlit Koi", RARITY_RARE, 1.0f, 6.5f, 1.1f, 1.1f, 1, 0.8f, 2.4f, 34, 0.70f,
                c(0.95f, 0.92f, 0.88f), c(1.00f, 0.98f, 0.95f), c(1.00f, 0.55f, 0.45f), c(0.90f, 0.22f, 0.15f), 0.65f,
                "A rare ornamental koi with red markings. Likes corn.");
        fish(12, "Phantom Eel", RARITY_RARE, 2.0f, 9.0f, 1.9f, 1.7f, 0, 2.0f, 4.0f, 36, 1.50f,
                c(0.16f, 0.10f, 0.30f), c(0.42f, 0.30f, 0.62f), c(0.55f, 0.35f, 0.90f), c(0.35f, 0.2f, 0.6f), 0f,
                "A shadow in the deep that twists and pulls. Eats worms.");
        fish(13, "Sunscale Arapaima", RARITY_LEGENDARY, 20f, 125f, 1.6f, 2.5f, 3, 1.5f, 3.5f, 38, 2.30f,
                c(0.30f, 0.42f, 0.25f), c(0.90f, 0.72f, 0.45f), c(0.85f, 0.30f, 0.15f), c(0.75f, 0.20f, 0.12f), 0.5f,
                "A river giant with red scales. Strikes a spoon lure.");
        fish(14, "Frost Char", RARITY_RARE, 0.5f, 4.0f, 1.7f, 1.3f, 2, 1.2f, 3.2f, 30, 0.55f,
                c(0.25f, 0.40f, 0.55f), c(0.85f, 0.92f, 0.98f), c(0.55f, 0.75f, 0.90f), c(0.85f, 0.45f, 0.55f), 0.5f,
                "An icy jewel of cold water. Bites bread.");
        fish(15, "Abyssal Grouper", RARITY_LEGENDARY, 15f, 130f, 1.2f, 2.4f, 5, 2.5f, 4.5f, 45, 2.00f,
                c(0.18f, 0.12f, 0.30f), c(0.35f, 0.28f, 0.50f), c(0.45f, 0.25f, 0.65f), c(0.12f, 0.08f, 0.22f), 0.3f,
                "A deep-sea monster with a huge pull. Attracted by glow bait.");

        bait(0, "Worm", 0, 1.0f, "Basic bait. Trout, perch, catfish and eels love it.");
        bait(1, "Corn", 20, 1.0f, "Sweet bait for carp, whitefish and koi.");
        bait(2, "Bread", 40, 1.0f, "Soft bait for goldfish and frost char.");
        bait(3, "Spoon Lure", 120, 1.15f, "Shiny lure for pike, bass and arapaima.");
        bait(4, "Shrimp", 260, 1.20f, "Ocean bait for salmon and tuna.");
        bait(5, "Glow Bait", 700, 1.80f, "Glows in deep water. Attracts rare fish.");
        bait(6, "Fish Roe", 1500, 2.40f, "Legendary bait. Attracts legendary fish.");

        rod(0, "Bamboo Rod", 0, 16f, 1.0f, 1.0f, 1.0f, c(0.72f, 0.58f, 0.30f));
        rod(1, "Fiberglass Rod", 400, 20f, 1.08f, 1.10f, 1.05f, c(0.25f, 0.55f, 0.80f));
        rod(2, "Carbon Rod", 1400, 24f, 1.20f, 1.20f, 1.12f, c(0.20f, 0.20f, 0.26f));
        rod(3, "Tournament Pro", 3600, 29f, 1.35f, 1.32f, 1.20f, c(0.82f, 0.22f, 0.22f));
        rod(4, "Legend Rod", 9000, 35f, 1.55f, 1.45f, 1.30f, c(0.95f, 0.78f, 0.25f));

        reel(0, "Spinning Reel", 0, 1.0f, 1.0f);
        reel(1, "Ball Bearing Reel", 700, 1.22f, 1.15f);
        reel(2, "Baitcaster", 2200, 1.45f, 1.30f);
        reel(3, "Carbon Reel", 5500, 1.72f, 1.50f);
        reel(4, "Gold Reel", 13000, 2.05f, 1.75f);

        line(0, "Basic Line", 0, 1.0f);
        line(1, "Braided Line", 500, 1.35f);
        line(2, "Fluorocarbon", 1600, 1.70f);
        line(3, "Spectra X", 4200, 2.20f);
        line(4, "Titan Line", 11000, 2.90f);

        loc(0, "Peaceful Forest Lake", 0, 1, 0, false, 0f, 0.55f, 1.0f,
                new int[]{0, 1, 3, 5, 6, 7, 8, 2, 11},
                c(0.04f, 0.24f, 0.30f), c(0.18f, 0.50f, 0.48f), c(0.22f, 0.42f, 0.16f), c(0.44f, 0.37f, 0.23f), c(0.45f, 0.44f, 0.42f), c(0.72f, 0.82f, 0.90f),
                "A calm forest lake with a wooden dock. Good fish for new anglers.");
        loc(1, "Mountain Lake", 600, 3, 1, false, 0.35f, 1.0f, 0.6f,
                new int[]{0, 2, 4, 6, 7, 10},
                c(0.03f, 0.20f, 0.34f), c(0.15f, 0.45f, 0.55f), c(0.26f, 0.40f, 0.22f), c(0.40f, 0.42f, 0.38f), c(0.42f, 0.44f, 0.48f), c(0.78f, 0.84f, 0.92f),
                "High peaks, cold water and snow. Home of pike and salmon.");
        loc(2, "Tropical River", 1800, 5, 0, false, 0f, 0.6f, 1.3f,
                new int[]{1, 3, 6, 8, 2, 11, 12, 13},
                c(0.02f, 0.36f, 0.40f), c(0.22f, 0.72f, 0.64f), c(0.16f, 0.48f, 0.18f), c(0.74f, 0.66f, 0.42f), c(0.50f, 0.46f, 0.40f), c(0.74f, 0.88f, 0.86f),
                "Warm turquoise water and lush jungle. Giant arapaima live here.");
        loc(3, "Deep Blue Ocean", 4500, 8, 0, false, 0f, 0.25f, 0.15f,
                new int[]{4, 9, 10, 15, 2},
                c(0.02f, 0.10f, 0.34f), c(0.06f, 0.36f, 0.58f), c(0.72f, 0.66f, 0.50f), c(0.55f, 0.52f, 0.45f), c(0.40f, 0.42f, 0.46f), c(0.70f, 0.82f, 0.92f),
                "Open ocean from a sea dock. Tuna and deep monsters roam below.");
        loc(4, "Frozen Lake", 8000, 10, 1, false, 0.9f, 0.85f, 0.7f,
                new int[]{7, 2, 0, 12, 14, 10},
                c(0.08f, 0.24f, 0.38f), c(0.45f, 0.68f, 0.82f), c(0.82f, 0.88f, 0.94f), c(0.72f, 0.78f, 0.86f), c(0.50f, 0.54f, 0.60f), c(0.84f, 0.90f, 0.96f),
                "A silent frozen lake under snowy mountains. Frost char and phantom eels.");
        loc(5, "Night Fishing", 12000, 12, 0, true, 0f, 0.7f, 1.0f,
                new int[]{3, 2, 11, 12, 15, 10, 14},
                c(0.02f, 0.08f, 0.20f), c(0.08f, 0.24f, 0.34f), c(0.14f, 0.26f, 0.16f), c(0.28f, 0.26f, 0.20f), c(0.30f, 0.32f, 0.36f), c(0.10f, 0.14f, 0.24f),
                "Fish under the moon and stars. Legendary species come out at night.");

        challenge(0, "First Catches", CH_TOTAL, -1, 5, 0f, 250, 60);
        challenge(1, "Trout Angler", CH_SPECIES, 0, 3, 0f, 180, 50);
        challenge(2, "Carp Master", CH_SPECIES, 1, 3, 0f, 150, 40);
        challenge(3, "Heavyweight", CH_WEIGHT, -1, 1, 5.0f, 350, 90);
        challenge(4, "Goldfish Collector", CH_SPECIES, 5, 2, 0f, 260, 70);
        challenge(5, "Pike Hunter", CH_SPECIES, 2, 2, 0f, 380, 100);
        challenge(6, "Legend Seeker", CH_LEGENDARY, -1, 1, 0f, 1200, 250);
        challenge(7, "Big Earner", CH_EARN, -1, 5000, 0f, 800, 160);
    }

    private static float[] c(float r, float g, float b) { return new float[]{r, g, b}; }

    private static void bait(int id, String name, int price, float rareBoost, String desc) {
        BaitDef b = new BaitDef();
        b.name = name; b.price = price; b.rareBoost = rareBoost; b.desc = desc;
        BAITS[id] = b;
    }

    private static void rod(int id, String name, int price, float range, float control, float hook, float reelBonus, float[] color) {
        RodDef r = new RodDef();
        r.name = name; r.price = price; r.castRange = range; r.control = control; r.hookFactor = hook; r.reelBonus = reelBonus; r.color = color;
        RODS[id] = r;
    }

    private static void reel(int id, String name, int price, float speed, float damping) {
        ReelDef r = new ReelDef();
        r.name = name; r.price = price; r.reelSpeed = speed; r.damping = damping;
        REELS[id] = r;
    }

    private static void line(int id, String name, int price, float strength) {
        LineDef l = new LineDef();
        l.name = name; l.price = price; l.strength = strength;
        LINES[id] = l;
    }

    private static void loc(int id, String name, int price, int reqLevel, int weatherDefault, boolean night, float snow,
                            float mountain, float trees, int[] species, float[] deep, float[] shallow,
                            float[] groundA, float[] groundB, float[] rock, float[] fog, String desc) {
        LocationDef l = new LocationDef();
        l.name = name; l.price = price; l.reqLevel = reqLevel; l.weatherDefault = weatherDefault; l.night = night;
        l.snow = snow; l.mountain = mountain; l.trees = trees; l.species = species;
        l.waterDeep = deep; l.waterShallow = shallow; l.groundA = groundA; l.groundB = groundB; l.rock = rock; l.fog = fog;
        l.desc = desc;
        LOCATIONS[id] = l;
    }

    private static void challenge(int id, String name, int type, int speciesId, int goal, float param, int coins, int xp) {
        ChallengeDef c = new ChallengeDef();
        c.name = name; c.type = type; c.speciesId = speciesId; c.goal = goal; c.param = param; c.coins = coins; c.xp = xp;
        CHALLENGES[id] = c;
    }

    public static int xpForNextLevel(int level) { return 120 + level * 90; }

    public static String challengeDesc(int id) {
        ChallengeDef c = CHALLENGES[id];
        switch (c.type) {
            case CH_TOTAL: return "Catch " + c.goal + " fish in total.";
            case CH_SPECIES: return "Catch " + c.goal + " " + FISH[c.speciesId].name + ".";
            case CH_WEIGHT: return "Catch a fish that weighs at least " + c.param + " kg.";
            case CH_LEGENDARY: return "Catch a legendary fish.";
            case CH_EARN: return "Earn " + c.goal + " coins in total.";
            default: return "";
        }
    }
}
