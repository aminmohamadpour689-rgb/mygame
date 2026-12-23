

package ir.aminmdp.mygame;

import android.content.Context;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import java.util.Locale;

import ir.aminmdp.mygame.audio.SoundEngine;
import ir.aminmdp.mygame.game.GameLogic;
import ir.aminmdp.mygame.game.GameState;
import ir.aminmdp.mygame.game.Definitions;
import ir.aminmdp.mygame.game.SceneRenderer;
import ir.aminmdp.mygame.ui.JoystickView;
import ir.aminmdp.mygame.ui.TensionView;
import ir.aminmdp.mygame.ui.Ui;

/** Single-activity game: hosts the 3D lake view, menus, shop, collection and in-game HUD. */
public class MainActivity extends AppCompatActivity implements SceneRenderer.Listener {

    private GameView gameView;
    private SceneRenderer renderer;
    private GameState state;
    private SoundEngine sound;

    private FrameLayout root;
    private FrameLayout uiLayer;
    private FrameLayout hudLayer;

    private boolean inGame = false;
    private int screenId = 0;
    private static final int SCREEN_MAIN = 0, SCREEN_PLAY = 1, SCREEN_SHOP = 2, SCREEN_COLLECTION = 3,
            SCREEN_CHALLENGES = 4, SCREEN_PROFILE = 5, SCREEN_SETTINGS = 6, SCREEN_SUMMARY = 7;

    private int selMode = Definitions.MODE_FREE;
    private int selLoc = 0;
    private int selChallenge = -1;
    private int shopTab = 0;

    // HUD views
    private TextView hudTitle, hudObjective, hudTimer, hudMoney, hudHint, hudBanner, hudTensionLabel;
    private TensionView tensionView;
    private JoystickView joystick;
    private ProgressBar powerBar;
    private LinearLayout powerRow, fightRow;
    private TextView reelBtn, leaveBtn;
    private LinearLayout catchCard;
    private TextView catchName, catchRarity, catchWeight, catchValue, catchXp;

    private long lastReelSfx = 0L;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Runnable hudTicker = new Runnable() {
        @Override
        public void run() {
            if (!inGame) return;
            updateHud();
            ui.postDelayed(this, 66);
        }
    };
    private final Runnable hideCatchCard = () -> {
        if (catchCard != null) catchCard.setVisibility(View.INVISIBLE);
    };
    private final Runnable hideBanner = () -> {
        if (hudBanner != null) hudBanner.setVisibility(View.INVISIBLE);
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        state = GameState.load(this);
        sound = new SoundEngine();
        sound.setVolumes(state.musicVol, state.sfxVol);
        sound.start();

        renderer = new SceneRenderer(state, sound, this);
        gameView = new GameView(this);
        gameView.setRenderer(renderer);

        root = new FrameLayout(this);
        root.setBackgroundColor(Ui.BG);
        root.addView(gameView, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        uiLayer = new FrameLayout(this);
        root.addView(uiLayer, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        hudLayer = new FrameLayout(this);
        buildHud();
        root.addView(hudLayer, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        hudLayer.setVisibility(View.GONE);

        setContentView(root);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        hideSystemBars();

        selLoc = firstUnlockedLocation();
        selChallenge = firstOpenChallenge();
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (inGame) {
                    leaveFishing();
                } else if (screenId != SCREEN_MAIN) {
                    showMainMenu();
                } else {
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                }
            }
        });
        showMainMenu();
    }

    private void hideSystemBars() {
        WindowInsetsControllerCompat c = WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        c.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        c.hide(WindowInsetsCompat.Type.systemBars());
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemBars();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (sound != null) sound.setPaused(false);
        gameView.onResume();
        if (inGame) {
            ui.removeCallbacks(hudTicker);
            ui.post(hudTicker);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        resetTouchControls();
        ui.removeCallbacks(hudTicker);
        gameView.queueEvent(() -> renderer.getLogic().releaseInputs());
        gameView.onPause();
        if (sound != null) sound.setPaused(true);
        state.save(this);
    }

    /** Clears held-input visuals so the joystick and reel button do not stay stuck. */
    private void resetTouchControls() {
        if (joystick != null) joystick.reset();
        setReelPressed(false);
    }

    private void setReelPressed(boolean pressed) {
        if (reelBtn == null) return;
        reelBtn.setPressed(pressed);
        if (pressed) {
            reelBtn.setBackground(Ui.oval(0xFF2AA0EE, 0xCCFFFFFF, 3f, this));
        } else {
            reelBtn.setBackground(Ui.oval(0xEE1769A8, 0x88FFFFFF, 2.5f, this));
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        ui.removeCallbacksAndMessages(null);
        state.save(this);
        if (sound != null) sound.release();
    }

    // ------------------------------------------------------------------ helpers

    private int firstUnlockedLocation() {
        for (int i = 0; i < state.unlockedLocations.length; i++) if (state.unlockedLocations[i]) return i;
        return 0;
    }

    private int firstOpenChallenge() {
        for (int i = 0; i < state.challengeClaimed.length; i++) if (!state.challengeClaimed[i]) return i;
        return -1;
    }

    private void persist() { state.save(this); }

    private void toast(String msg) { Toast.makeText(this, msg, Toast.LENGTH_SHORT).show(); }

    private void vibrate(int ms) {
        try {
            VibratorManager vm = (VibratorManager) getSystemService(Context.VIBRATOR_MANAGER_SERVICE);
            if (vm == null) return;
            Vibrator v = vm.getDefaultVibrator();
            if (v.hasVibrator()) v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE));
        } catch (Exception ignored) {
        }
    }

    private void setScreen(View v, int id) {
        boolean changed = (id != screenId);
        screenId = id;
        uiLayer.removeAllViews();
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT);
        uiLayer.addView(v, lp);
        uiLayer.setVisibility(View.VISIBLE);
        hudLayer.setVisibility(View.GONE);
        if (changed) {
            v.setAlpha(0f);
            v.setTranslationY(Ui.dp(this, 14));
            v.animate().alpha(1f).translationY(0f).setDuration(180).start();
        }
    }

    private LinearLayout col() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        return c;
    }

    private LinearLayout row() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.HORIZONTAL);
        c.setGravity(Gravity.CENTER_VERTICAL);
        return c;
    }

    private View gap(int dp) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, dp)));
        return v;
    }

    private View hgap(int dp) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, dp), 1));
        return v;
    }

    private FrameLayout wrapPanel(LinearLayout content, float widthFraction, float maxWidthDp) {
        int screenW = getResources().getDisplayMetrics().widthPixels;
        int w = Math.min(Ui.dp(this, maxWidthDp), (int) (screenW * widthFraction));
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.setVerticalScrollBarEnabled(false);
        sv.setBackground(Ui.round(Ui.PANEL, 18f, 0x44FFFFFF, 1.2f, this));
        sv.setElevation(Ui.dp(this, 8));
        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 14));
        sv.addView(outer, new ScrollView.LayoutParams(ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        outer.addView(content, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        FrameLayout rootF = new FrameLayout(this);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(w, FrameLayout.LayoutParams.MATCH_PARENT);
        lp.gravity = Gravity.START;
        lp.setMargins(Ui.dp(this, 10), Ui.dp(this, 8), 0, Ui.dp(this, 8));
        rootF.addView(sv, lp);
        return rootF;
    }

    private void addHeader(LinearLayout c, String title) {
        LinearLayout r = row();
        TextView back = Ui.smallButton(this, "< Back", v -> showMainMenu());
        r.addView(back);
        r.addView(hgap(12));
        r.addView(Ui.title(this, title, 20f));
        View sp = new View(this);
        r.addView(sp, new LinearLayout.LayoutParams(0, 1, 1f));
        r.addView(Ui.text(this, state.money + " coins", 14f, Ui.GOLD, true));
        c.addView(r);
        c.addView(gap(12));
    }

    private LinearLayout card() {
        LinearLayout c = row();
        c.setBackground(Ui.round(Ui.CARD, 12f, 0x22FFFFFF, 1f, this));
        c.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
        return c;
    }

    private ProgressBar progressBar(int color, int progress) {
        ProgressBar pb = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        pb.setMax(100);
        pb.setProgress(progress);
        pb.setProgressTintList(ColorStateList.valueOf(color));
        pb.setProgressBackgroundTintList(ColorStateList.valueOf(0x33FFFFFF));
        pb.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 10)));
        return pb;
    }

    // ------------------------------------------------------------------ main menu

    private void showMainMenu() {
        inGame = false;
        ui.removeCallbacks(hudTicker);
        final int menuLoc = state.unlockedLocations[selLoc] ? selLoc : 0;
        gameView.queueEvent(() -> {
            if (!renderer.getLogic().active) {
                renderer.setLocation(menuLoc);
                renderer.setMenuMode(true);
            }
        });

        LinearLayout c = col();
        TextView title = Ui.title(this, "ULTIMATE FISHING ADVENTURE", 24f);
        c.addView(title);
        c.addView(Ui.text(this, "Catch fish, upgrade gear, explore new waters.", 12f, Ui.SUB, false));
        c.addView(gap(12));

        LinearLayout stats = card();
        stats.setOrientation(LinearLayout.VERTICAL);
        LinearLayout top = row();
        top.addView(Ui.text(this, "LEVEL " + state.level, 16f, Ui.TEXT, true));
        View sp = new View(this);
        top.addView(sp, new LinearLayout.LayoutParams(0, 1, 1f));
        top.addView(Ui.text(this, state.money + " coins", 16f, Ui.GOLD, true));
        stats.addView(top);
        stats.addView(gap(6));
        stats.addView(progressBar(Ui.GREEN, xpPercent()));
        stats.addView(gap(4));
        stats.addView(Ui.text(this, state.xp + " / " + Definitions.xpForNextLevel(state.level) + " XP to next level", 11f, Ui.SUB, false));
        c.addView(stats);
        c.addView(gap(12));

        c.addView(menuButton("PLAY", true, v -> showPlayScreen()));
        c.addView(gap(8));
        c.addView(menuButton("SHOP & UPGRADES", false, v -> showShop(shopTab)));
        c.addView(gap(8));
        c.addView(menuButton("FISH COLLECTION  (" + caughtSpeciesCount() + "/" + Definitions.FISH.length + ")", false, v -> showCollection()));
        c.addView(gap(8));
        c.addView(menuButton("CHALLENGES", false, v -> showChallenges()));
        c.addView(gap(8));
        c.addView(menuButton("PROFILE", false, v -> showProfile()));
        c.addView(gap(8));
        c.addView(menuButton("SETTINGS", false, v -> showSettings()));
        c.addView(gap(12));

        Definitions.RodDef rod = Definitions.RODS[state.eqRod];
        String gear = "Rod: " + rod.name + "   Reel: " + Definitions.REELS[state.eqReel].name + "   Line: " + Definitions.LINES[state.eqLine].name + "   Bait: " + Definitions.BAITS[state.eqBait].name;
        c.addView(Ui.text(this, gear, 11f, Ui.SUB, false));

        setScreen(wrapPanel(c, 0.44f, 400f), SCREEN_MAIN);
    }

    private int xpPercent() {
        return Math.min(100, Math.round(100f * state.xp / Definitions.xpForNextLevel(state.level)));
    }

    private int caughtSpeciesCount() {
        int n = 0;
        for (int c : state.caughtCount) if (c > 0) n++;
        return n;
    }

    private TextView menuButton(String label, boolean primary, View.OnClickListener l) {
        TextView b = Ui.button(this, label, primary, l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, primary ? 54 : 44));
        b.setLayoutParams(lp);
        return b;
    }

    // ------------------------------------------------------------------ play screen

    private void showPlayScreen() {
        inGame = false;
        final float frac = 0.66f;
        LinearLayout c = col();
        addHeader(c, "GO FISHING");

        c.addView(Ui.text(this, "GAME MODE", 12f, Ui.SUB, true));
        c.addView(gap(6));
        LinearLayout modes = row();
        for (int m = 0; m < 4; m++) {
            final int mode = m;
            TextView b = Ui.text(this, Definitions.MODE_NAMES[m].replace("Fishing", "Fish"), 12f, selMode == m ? 0xFF04202E : Ui.TEXT, true);
            b.setGravity(Gravity.CENTER);
            b.setPadding(Ui.dp(this, 6), Ui.dp(this, 9), Ui.dp(this, 6), Ui.dp(this, 9));
            b.setBackground(Ui.round(selMode == m ? Ui.GOLD : 0xFF23445E, 10f, 0x33FFFFFF, 1f, this));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(Ui.dp(this, 2), 0, Ui.dp(this, 2), 0);
            b.setLayoutParams(lp);
            b.setOnClickListener(v -> {
                selMode = mode;
                sound.play(SoundEngine.SFX_CLICK);
                showPlayScreen();
            });
            modes.addView(b);
        }
        c.addView(modes);
        c.addView(gap(6));
        c.addView(Ui.text(this, Definitions.MODE_DESCS[selMode], 12f, Ui.SUB, false));

        if (selMode == Definitions.MODE_CHALLENGE) {
            c.addView(gap(8));
            c.addView(Ui.text(this, "CHOOSE A CHALLENGE", 12f, Ui.SUB, true));
            c.addView(gap(4));
            HorizontalScrollView hsv = new HorizontalScrollView(this);
            hsv.setHorizontalScrollBarEnabled(false);
            LinearLayout chips = row();
            if (selChallenge < 0 || selChallenge >= Definitions.CHALLENGES.length || state.challengeClaimed[selChallenge]) {
                selChallenge = firstOpenChallenge();
            }
            for (int i = 0; i < Definitions.CHALLENGES.length; i++) {
                if (state.challengeClaimed[i]) continue;
                final int id = i;
                boolean done = state.challengeProgress(i) >= Definitions.CHALLENGES[i].goal;
                TextView chip = Ui.text(this, Definitions.CHALLENGES[i].name + (done ? " (ready)" : ""), 12f, selChallenge == i ? 0xFF04202E : Ui.TEXT, true);
                chip.setPadding(Ui.dp(this, 10), Ui.dp(this, 7), Ui.dp(this, 10), Ui.dp(this, 7));
                chip.setBackground(Ui.round(selChallenge == i ? Ui.GOLD : 0xFF23445E, 10f, 0x33FFFFFF, 1f, this));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                lp.setMargins(0, 0, Ui.dp(this, 6), 0);
                chip.setLayoutParams(lp);
                chip.setOnClickListener(v -> {
                    selChallenge = id;
                    showPlayScreen();
                });
                chips.addView(chip);
            }
            if (selChallenge >= Definitions.CHALLENGES.length) selChallenge = -1;
            if (chips.getChildCount() == 0) {
                chips.addView(Ui.text(this, "All challenges are complete!", 12f, Ui.GREEN, false));
                selChallenge = -1;
            }
            hsv.addView(chips);
            c.addView(hsv);
            if (selChallenge >= 0) {
                Definitions.ChallengeDef ch = Definitions.CHALLENGES[selChallenge];
                c.addView(gap(4));
                c.addView(Ui.text(this, Definitions.challengeDesc(selChallenge) + "  Reward: " + ch.coins + " coins, " + ch.xp + " XP. Time: 2:30.", 11f, Ui.GOLD, false));
            }
        }

        c.addView(gap(10));
        c.addView(Ui.text(this, "FISHING LOCATION", 12f, Ui.SUB, true));
        c.addView(gap(6));

        for (int i = 0; i < Definitions.LOCATIONS.length; i++) {
            final int id = i;
            Definitions.LocationDef loc = Definitions.LOCATIONS[i];
            boolean unlocked = state.unlockedLocations[i];
            LinearLayout cardL = card();
            cardL.setBackground(Ui.round(unlocked && selLoc == i ? 0xCC1E4E70 : Ui.CARD, 12f,
                    unlocked && selLoc == i ? Ui.GOLD : 0x22FFFFFF, unlocked && selLoc == i ? 2f : 1f, this));
            LinearLayout left = col();
            left.addView(Ui.text(this, loc.name, 15f, Ui.TEXT, true));
            left.addView(Ui.text(this, loc.desc, 11f, Ui.SUB, false));
            StringBuilder sp = new StringBuilder("Fish here: ");
            int shown = 0;
            for (int sid : loc.species) {
                if (shown > 0) sp.append(", ");
                sp.append(Definitions.FISH[sid].name);
                if (++shown >= 4) { sp.append("..."); break; }
            }
            left.addView(Ui.text(this, sp.toString(), 10f, Ui.SUB, false));
            cardL.addView(left, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            cardL.addView(hgap(8));
            if (unlocked) {
                TextView tag = Ui.text(this, selLoc == i ? "SELECTED" : "TAP TO SELECT", 11f, selLoc == i ? Ui.GOLD : Ui.GREEN, true);
                tag.setPadding(Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6));
                cardL.addView(tag);
                cardL.setOnClickListener(v -> {
                    selLoc = id;
                    showPlayScreen();
                });
            } else {
                LinearLayout right = col();
                right.setGravity(Gravity.END);
                if (state.level < loc.reqLevel) {
                    right.addView(Ui.text(this, "Level " + loc.reqLevel + " needed", 11f, Ui.RED, true));
                    right.addView(Ui.text(this, loc.price + " coins", 11f, Ui.SUB, false));
                } else {
                    TextView unlock = Ui.smallButton(this, "Unlock  " + loc.price, v -> {
                        if (state.unlockLocation(id)) {
                            selLoc = id;
                            sound.play(SoundEngine.SFX_BUY);
                            persist();
                            toast("Unlocked: " + Definitions.LOCATIONS[id].name);
                            showPlayScreen();
                        } else {
                            toast("Not enough coins.");
                        }
                    });
                    right.addView(Ui.text(this, "Level " + loc.reqLevel, 11f, Ui.GREEN, true));
                    right.addView(gap(4));
                    right.addView(unlock);
                }
                cardL.addView(right);
            }
            c.addView(cardL);
            c.addView(gap(6));
        }

        c.addView(gap(8));
        LinearLayout actions = row();
        TextView back = Ui.button(this, "BACK", false, v -> showMainMenu());
        back.setLayoutParams(new LinearLayout.LayoutParams(0, Ui.dp(this, 52), 1f));
        actions.addView(back);
        actions.addView(hgap(10));
        boolean canStart = state.unlockedLocations[selLoc] && (selMode != Definitions.MODE_CHALLENGE || selChallenge >= 0);
        TextView start = Ui.button(this, canStart ? "START FISHING" : (selMode == Definitions.MODE_CHALLENGE ? "NO CHALLENGE OPEN" : "LOCKED"), true, v -> {
            if (state.unlockedLocations[selLoc] && (selMode != Definitions.MODE_CHALLENGE || selChallenge >= 0)) {
                startFishing(selMode, selLoc, selMode == Definitions.MODE_CHALLENGE ? selChallenge : -1);
            }
        });
        start.setLayoutParams(new LinearLayout.LayoutParams(0, Ui.dp(this, 52), 1.2f));
        start.setAlpha(canStart ? 1f : 0.45f);
        actions.addView(start);
        c.addView(actions);

        // update the 3D background preview for the selected location
        final int previewLoc = state.unlockedLocations[selLoc] ? selLoc : 0;
        gameView.queueEvent(() -> {
            if (!renderer.getLogic().active) renderer.setLocation(previewLoc);
        });
        setScreen(wrapPanel(c, frac, 620f), SCREEN_PLAY);
    }

    // ------------------------------------------------------------------ shop

    private void showShop(int tab) {
        shopTab = tab;
        inGame = false;
        LinearLayout c = col();
        addHeader(c, "SHOP & UPGRADES");

        LinearLayout tabs = row();
        String[] names = {"RODS", "REELS", "LINES", "BAITS"};
        for (int i = 0; i < 4; i++) {
            final int t = i;
            TextView b = Ui.text(this, names[i], 13f, shopTab == i ? 0xFF04202E : Ui.TEXT, true);
            b.setGravity(Gravity.CENTER);
            b.setPadding(Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8));
            b.setBackground(Ui.round(shopTab == i ? Ui.GOLD : 0xFF23445E, 10f, 0x33FFFFFF, 1f, this));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(Ui.dp(this, 2), 0, Ui.dp(this, 2), 0);
            b.setLayoutParams(lp);
            b.setOnClickListener(v -> {
                sound.play(SoundEngine.SFX_CLICK);
                showShop(t);
            });
            tabs.addView(b);
        }
        c.addView(tabs);
        c.addView(gap(8));
        c.addView(Ui.text(this, "Better gear gives longer casts, faster reeling and stronger lines that do not snap.", 11f, Ui.SUB, false));
        c.addView(gap(8));

        if (shopTab == 0) {
            for (int i = 0; i < Definitions.RODS.length; i++) {
                final int id = i;
                Definitions.RodDef r = Definitions.RODS[i];
                String stats = String.format(Locale.US, "Cast %.0f m  ·  Control x%.2f  ·  Reel x%.2f  ·  Hook window x%.2f", r.castRange, r.control, r.reelBonus, r.hookFactor);
                c.addView(shopCard(r.name, stats, state.ownedRods[i], state.eqRod == i, r.price,
                        () -> state.eqRod = id, () -> state.buyRod(id), () -> showShop(0)));
                c.addView(gap(6));
            }
        } else if (shopTab == 1) {
            for (int i = 0; i < Definitions.REELS.length; i++) {
                final int id = i;
                Definitions.ReelDef r = Definitions.REELS[i];
                String stats = String.format(Locale.US, "Reel speed x%.2f  ·  Tension damping x%.2f", r.reelSpeed, r.damping);
                c.addView(shopCard(r.name, stats, state.ownedReels[i], state.eqReel == i, r.price,
                        () -> state.eqReel = id, () -> state.buyReel(id), () -> showShop(1)));
                c.addView(gap(6));
            }
        } else if (shopTab == 2) {
            for (int i = 0; i < Definitions.LINES.length; i++) {
                final int id = i;
                Definitions.LineDef l = Definitions.LINES[i];
                String stats = String.format(Locale.US, "Strength x%.2f  (stronger lines take more tension before breaking)", l.strength);
                c.addView(shopCard(l.name, stats, state.ownedLines[i], state.eqLine == i, l.price,
                        () -> state.eqLine = id, () -> state.buyLine(id), () -> showShop(2)));
                c.addView(gap(6));
            }
        } else {
            for (int i = 0; i < Definitions.BAITS.length; i++) {
                final int id = i;
                Definitions.BaitDef b = Definitions.BAITS[i];
                String stats = b.desc + (b.rareBoost > 1f ? String.format(Locale.US, "  Rare boost x%.1f", b.rareBoost) : "");
                c.addView(shopCard(b.name, stats, state.ownedBaits[i], state.eqBait == i, b.price,
                        () -> state.eqBait = id, () -> state.buyBait(id), () -> showShop(3)));
                c.addView(gap(6));
            }
        }

        c.addView(gap(10));
        Definitions.RodDef rod = Definitions.RODS[state.eqRod];
        c.addView(Ui.text(this, "Equipped: " + rod.name + " · " + Definitions.REELS[state.eqReel].name + " · " + Definitions.LINES[state.eqLine].name + " · " + Definitions.BAITS[state.eqBait].name, 11f, Ui.SUB, false));
        setScreen(wrapPanel(c, 0.58f, 560f), SCREEN_SHOP);
    }

    private interface EqSetter { void set(); }

    private View shopCard(String name, String stats, boolean owned, boolean equipped, int price, EqSetter equip, BuyAction buy, Runnable refresh) {
        LinearLayout cardL = card();
        LinearLayout left = col();
        left.addView(Ui.text(this, name, 15f, Ui.TEXT, true));
        left.addView(Ui.text(this, stats, 11f, Ui.SUB, false));
        cardL.addView(left, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        cardL.addView(hgap(8));
        if (owned) {
            if (equipped) {
                cardL.addView(Ui.text(this, "EQUIPPED", 12f, Ui.GOLD, true));
            } else {
                TextView eq = Ui.smallButton(this, "EQUIP", v -> {
                    equip.set();
                    sound.play(SoundEngine.SFX_CLICK);
                    persist();
                    refresh.run();
                });
                cardL.addView(eq);
            }
        } else {
            TextView buyB = Ui.smallButton(this, "BUY  " + price, v -> {
                if (buy.run()) {
                    equip.set();
                    sound.play(SoundEngine.SFX_BUY);
                    persist();
                    toast("Bought: " + name);
                } else {
                    toast("Not enough coins.");
                }
                refresh.run();
            });
            cardL.addView(buyB);
        }
        return cardL;
    }

    private interface BuyAction { boolean run(); }

    // ------------------------------------------------------------------ collection

    private void showCollection() {
        inGame = false;
        LinearLayout c = col();
        addHeader(c, "FISH COLLECTION");
        c.addView(Ui.text(this, caughtSpeciesCount() + " of " + Definitions.FISH.length + " species caught  ·  Best catch: " + String.format(Locale.US, "%.2f kg", state.bestWeightOverall), 12f, Ui.SUB, false));
        c.addView(gap(8));
        LinearLayout pair = null;
        for (int i = 0; i < Definitions.FISH.length; i++) {
            Definitions.FishSpecies sp = Definitions.FISH[i];
            LinearLayout f = col();
            f.setBackground(Ui.round(Ui.CARD, 12f, 0x22FFFFFF, 1f, this));
            f.setPadding(Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 8));
            f.addView(Ui.text(this, sp.name, 14f, Definitions.RARITY_COLORS[sp.rarity], true));
            f.addView(Ui.text(this, Definitions.RARITY_NAMES[sp.rarity] + "  ·  " + sp.minKg + " - " + sp.maxKg + " kg  ·  " + sp.valuePerKg + " coins/kg", 10f, Ui.SUB, false));
            if (state.caughtCount[i] > 0) {
                f.addView(Ui.text(this, "Caught " + state.caughtCount[i] + "  ·  Best " + String.format(Locale.US, "%.2f kg", state.bestWeight[i]), 11f, Ui.GREEN, true));
            } else {
                f.addView(Ui.text(this, "Not caught yet", 11f, Ui.RED, false));
            }
            f.addView(Ui.text(this, sp.desc, 10f, Ui.SUB, false));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(Ui.dp(this, 2), Ui.dp(this, 2), Ui.dp(this, 2), Ui.dp(this, 2));
            f.setLayoutParams(lp);
            if (pair == null) {
                pair = row();
                pair.setGravity(Gravity.TOP);
                c.addView(pair);
            }
            pair.addView(f);
            if (pair.getChildCount() == 2) {
                c.addView(gap(4));
                pair = null;
            }
        }
        if (pair != null) {
            View fill = new View(this);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, 1, 1f);
            lp.setMargins(Ui.dp(this, 2), 0, Ui.dp(this, 2), 0);
            fill.setLayoutParams(lp);
            pair.addView(fill);
        }
        setScreen(wrapPanel(c, 0.80f, 860f), SCREEN_COLLECTION);
    }

    // ------------------------------------------------------------------ challenges

    private void showChallenges() {
        inGame = false;
        LinearLayout c = col();
        addHeader(c, "CHALLENGES");
        c.addView(Ui.text(this, "Complete challenges to earn coins and XP. Open Play -> Challenge to attempt one with a timer.", 11f, Ui.SUB, false));
        c.addView(gap(8));
        for (int i = 0; i < Definitions.CHALLENGES.length; i++) {
            final int id = i;
            Definitions.ChallengeDef ch = Definitions.CHALLENGES[i];
            int prog = state.challengeProgress(i);
            boolean done = prog >= ch.goal;
            boolean claimed = state.challengeClaimed[i];
            LinearLayout cardL = card();
            LinearLayout left = col();
            left.addView(Ui.text(this, ch.name, 15f, Ui.TEXT, true));
            left.addView(Ui.text(this, Definitions.challengeDesc(i), 11f, Ui.SUB, false));
            left.addView(gap(4));
            left.addView(Ui.text(this, "Progress: " + (ch.type == Definitions.CH_WEIGHT ? (done ? "Done" : String.format(Locale.US, "Best %.2f / %.1f kg", state.bestWeightOverall, ch.param)) : prog + " / " + ch.goal), 11f, Ui.GOLD, false));
            cardL.addView(left, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            cardL.addView(hgap(8));
            LinearLayout right = col();
            right.setGravity(Gravity.END);
            right.addView(Ui.text(this, ch.coins + " coins", 12f, Ui.GOLD, true));
            right.addView(Ui.text(this, ch.xp + " XP", 11f, Ui.SUB, false));
            right.addView(gap(4));
            if (claimed) {
                right.addView(Ui.text(this, "CLAIMED", 11f, Ui.GREEN, true));
            } else if (done) {
                TextView claim = Ui.smallButton(this, "CLAIM", v -> {
                    if (state.claimChallenge(id)) {
                        sound.play(SoundEngine.SFX_BUY);
                        persist();
                        toast("Reward: " + ch.coins + " coins, " + ch.xp + " XP");
                        showChallenges();
                    }
                });
                right.addView(claim);
            } else {
                right.addView(Ui.text(this, "IN PROGRESS", 10f, Ui.SUB, false));
            }
            cardL.addView(right);
            c.addView(cardL);
            c.addView(gap(6));
        }
        setScreen(wrapPanel(c, 0.66f, 640f), SCREEN_CHALLENGES);
    }

    // ------------------------------------------------------------------ profile

    private void showProfile() {
        inGame = false;
        LinearLayout c = col();
        addHeader(c, "PROFILE");
        LinearLayout stats = card();
        stats.setOrientation(LinearLayout.VERTICAL);
        addStat(stats, "Level", String.valueOf(state.level));
        addStat(stats, "Experience", state.xp + " / " + Definitions.xpForNextLevel(state.level) + " XP");
        addStat(stats, "Coins", String.valueOf(state.money));
        addStat(stats, "Fish caught", String.valueOf(state.totalCaught));
        addStat(stats, "Total earned", Math.round(state.totalEarned) + " coins");
        addStat(stats, "Best catch", String.format(Locale.US, "%.2f kg", state.bestWeightOverall));
        addStat(stats, "Legendary fish", String.valueOf(state.legendaryCaught()));
        addStat(stats, "Species discovered", caughtSpeciesCount() + " / " + Definitions.FISH.length);
        c.addView(stats);
        c.addView(gap(10));
        c.addView(Ui.text(this, "EQUIPMENT", 12f, Ui.SUB, true));
        c.addView(gap(4));
        LinearLayout gear = card();
        gear.setOrientation(LinearLayout.VERTICAL);
        addStat(gear, "Rod", Definitions.RODS[state.eqRod].name);
        addStat(gear, "Reel", Definitions.REELS[state.eqReel].name);
        addStat(gear, "Line", Definitions.LINES[state.eqLine].name);
        addStat(gear, "Bait", Definitions.BAITS[state.eqBait].name);
        c.addView(gear);
        c.addView(gap(10));
        c.addView(Ui.text(this, "Locations unlocked: " + unlockedLocationCount() + " / " + Definitions.LOCATIONS.length, 12f, Ui.SUB, false));
        setScreen(wrapPanel(c, 0.50f, 460f), SCREEN_PROFILE);
    }

    private int unlockedLocationCount() {
        int n = 0;
        for (boolean b : state.unlockedLocations) if (b) n++;
        return n;
    }

    private void addStat(LinearLayout parent, String k, String v) {
        LinearLayout r = row();
        r.setPadding(0, Ui.dp(this, 3), 0, Ui.dp(this, 3));
        r.addView(Ui.text(this, k, 13f, Ui.SUB, false));
        View sp = new View(this);
        r.addView(sp, new LinearLayout.LayoutParams(0, 1, 1f));
        r.addView(Ui.text(this, v, 13f, Ui.TEXT, true));
        parent.addView(r);
    }

    // ------------------------------------------------------------------ settings

    private void showSettings() {
        inGame = false;
        LinearLayout c = col();
        addHeader(c, "SETTINGS");

        c.addView(Ui.text(this, "GRAPHICS QUALITY", 12f, Ui.SUB, true));
        c.addView(gap(6));
        LinearLayout q = row();
        String[] qn = {"LOW", "MEDIUM", "HIGH"};
        for (int i = 0; i < 3; i++) {
            final int lvl = i;
            TextView b = Ui.text(this, qn[i], 13f, state.quality == i ? 0xFF04202E : Ui.TEXT, true);
            b.setGravity(Gravity.CENTER);
            b.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
            b.setBackground(Ui.round(state.quality == i ? Ui.GOLD : 0xFF23445E, 10f, 0x33FFFFFF, 1f, this));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(Ui.dp(this, 3), 0, Ui.dp(this, 3), 0);
            b.setLayoutParams(lp);
            b.setOnClickListener(v -> {
                state.quality = lvl;
                gameView.queueEvent(() -> renderer.setQuality(lvl));
                persist();
                showSettings();
            });
            q.addView(b);
        }
        c.addView(q);
        c.addView(gap(4));
        c.addView(Ui.text(this, "Low: shorter view distance and fewer effects. High: full distance and rain detail.", 11f, Ui.SUB, false));
        c.addView(gap(14));

        c.addView(Ui.text(this, "MUSIC VOLUME", 12f, Ui.SUB, true));
        SeekBar music = seekBar(Math.round(state.musicVol * 100), p -> {
            state.musicVol = p / 100f;
            sound.setVolumes(state.musicVol, state.sfxVol);
        });
        c.addView(music);
        c.addView(gap(10));
        c.addView(Ui.text(this, "SOUND EFFECTS VOLUME", 12f, Ui.SUB, true));
        SeekBar sfx = seekBar(Math.round(state.sfxVol * 100), p -> {
            state.sfxVol = p / 100f;
            sound.setVolumes(state.musicVol, state.sfxVol);
        });
        c.addView(sfx);
        c.addView(gap(14));

        TextView test = Ui.button(this, "TEST SOUND", false, v -> sound.play(SoundEngine.SFX_CATCH));
        test.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 44)));
        c.addView(test);
        c.addView(gap(8));
        c.addView(Ui.text(this, "Audio is generated in real time, so no sound files are needed. Progress saves automatically.", 11f, Ui.SUB, false));

        setScreen(wrapPanel(c, 0.50f, 480f), SCREEN_SETTINGS);
    }

    private interface SeekAction { void on(int progress); }

    private SeekBar seekBar(int progress, SeekAction action) {
        SeekBar sb = new SeekBar(this);
        sb.setMax(100);
        sb.setProgress(progress);
        sb.setProgressTintList(ColorStateList.valueOf(Ui.GOLD));
        sb.setThumbTintList(ColorStateList.valueOf(Ui.GOLD));
        sb.setProgressBackgroundTintList(ColorStateList.valueOf(0x44FFFFFF));
        sb.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int p, boolean fromUser) { if (fromUser) action.on(p); }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) { persist(); }
        });
        return sb;
    }

    // ------------------------------------------------------------------ HUD

    private void buildHud() {
        // top-left info panel
        LinearLayout info = col();
        info.setBackground(Ui.round(0xCC0C2233, 14f, 0x33FFFFFF, 1f, this));
        info.setPadding(Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 8));
        hudTitle = Ui.text(this, "", 14f, Ui.TEXT, true);
        hudObjective = Ui.text(this, "", 11f, Ui.SUB, false);
        hudTimer = Ui.text(this, "", 15f, Ui.GOLD, true);
        info.addView(hudTitle);
        info.addView(hudObjective);
        info.addView(hudTimer);
        int screenW = getResources().getDisplayMetrics().widthPixels;
        FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(Math.min(Ui.dp(this, 360), screenW - Ui.dp(this, 150)), FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START);
        ilp.setMargins(Ui.dp(this, 14), Ui.dp(this, 12), 0, 0);
        hudLayer.addView(info, ilp);

        // top-right money
        hudMoney = Ui.text(this, "", 15f, Ui.GOLD, true);
        hudMoney.setBackground(Ui.round(0xCC0C2233, 14f, 0x33FFFFFF, 1f, this));
        hudMoney.setPadding(Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 8));
        FrameLayout.LayoutParams mlp = new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.END);
        mlp.setMargins(0, Ui.dp(this, 12), Ui.dp(this, 14), 0);
        hudLayer.addView(hudMoney, mlp);

        // banner
        hudBanner = Ui.text(this, "", 24f, Ui.GOLD, true);
        hudBanner.setShadowLayer(8f, 0f, 3f, 0xDD000000);
        hudBanner.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        blp.setMargins(0, Ui.dp(this, 112), 0, 0);
        hudLayer.addView(hudBanner, blp);
        hudBanner.setVisibility(View.INVISIBLE);

        // bottom-center panel: hint + power + tension
        LinearLayout bottom = col();
        bottom.setBackground(Ui.round(0xCC0C2233, 14f, 0x33FFFFFF, 1f, this));
        bottom.setPadding(Ui.dp(this, 14), Ui.dp(this, 8), Ui.dp(this, 14), Ui.dp(this, 10));
        hudHint = Ui.text(this, "", 13f, Ui.TEXT, true);
        hudHint.setGravity(Gravity.CENTER);
        bottom.addView(hudHint);
        bottom.addView(gap(6));

        powerRow = row();
        powerRow.addView(Ui.text(this, "CAST POWER", 10f, Ui.SUB, true));
        powerRow.addView(hgap(8));
        powerBar = progressBar(Ui.GOLD, 0);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(0, Ui.dp(this, 10), 1f);
        plp.gravity = Gravity.CENTER_VERTICAL;
        powerBar.setLayoutParams(plp);
        powerRow.addView(powerBar);
        bottom.addView(powerRow);
        powerRow.setVisibility(View.GONE);

        fightRow = col();
        tensionView = new TensionView(this);
        tensionView.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 26)));
        fightRow.addView(tensionView);
        hudTensionLabel = Ui.text(this, "", 10f, Ui.SUB, true);
        hudTensionLabel.setGravity(Gravity.CENTER);
        fightRow.addView(hudTensionLabel);
        bottom.addView(fightRow);
        fightRow.setVisibility(View.GONE);

        int bottomW = Math.max(Ui.dp(this, 220), Math.min(Ui.dp(this, 420), screenW - Ui.dp(this, 300)));
        FrameLayout.LayoutParams blp2 = new FrameLayout.LayoutParams(bottomW, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        blp2.setMargins(0, 0, 0, Ui.dp(this, 14));
        hudLayer.addView(bottom, blp2);

        // reel button
        reelBtn = Ui.text(this, "REEL", 15f, Ui.TEXT, true);
        reelBtn.setGravity(Gravity.CENTER);
        reelBtn.setBackground(Ui.oval(0xEE1769A8, 0x88FFFFFF, 2.5f, this));
        reelBtn.setElevation(Ui.dp(this, 6));
        FrameLayout.LayoutParams rlp = new FrameLayout.LayoutParams(Ui.dp(this, 104), Ui.dp(this, 104), Gravity.BOTTOM | Gravity.END);
        rlp.setMargins(0, 0, Ui.dp(this, 24), Ui.dp(this, 20));
        hudLayer.addView(reelBtn, rlp);
        reelBtn.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    setReelPressed(true);
                    gameView.queueEvent(() -> renderer.getLogic().setReelHeld(true));
                    sound.play(SoundEngine.SFX_REEL);
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    setReelPressed(false);
                    gameView.queueEvent(() -> renderer.getLogic().setReelHeld(false));
                    return true;
                default:
                    return true;
            }
        });
        reelBtn.setVisibility(View.INVISIBLE);

        // leave button (top-left, below the info panel)
        leaveBtn = Ui.smallButton(this, "LEAVE", v -> leaveFishing());
        FrameLayout.LayoutParams llp = new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START);
        llp.setMargins(Ui.dp(this, 14), Ui.dp(this, 96), 0, 0);
        hudLayer.addView(leaveBtn, llp);

        // movement joystick (bottom-left)
        joystick = new JoystickView(this, (x, z) -> gameView.queueEvent(() -> renderer.getLogic().setMoveInput(x, z)));
        int joySize = Ui.dp(this, 118);
        FrameLayout.LayoutParams jlp = new FrameLayout.LayoutParams(joySize, joySize, Gravity.BOTTOM | Gravity.START);
        jlp.setMargins(Ui.dp(this, 18), 0, 0, Ui.dp(this, 22));
        hudLayer.addView(joystick, jlp);

        // catch card
        catchCard = col();
        catchCard.setGravity(Gravity.CENTER_HORIZONTAL);
        catchCard.setBackground(Ui.round(0xF0122A40, 20f, Ui.GOLD, 2f, this));
        catchCard.setPadding(Ui.dp(this, 30), Ui.dp(this, 18), Ui.dp(this, 30), Ui.dp(this, 18));
        catchCard.setElevation(Ui.dp(this, 12));
        catchName = Ui.title(this, "", 24f);
        catchRarity = Ui.text(this, "", 13f, Ui.SUB, true);
        catchWeight = Ui.text(this, "", 16f, Ui.TEXT, true);
        catchValue = Ui.text(this, "", 18f, Ui.GOLD, true);
        catchXp = Ui.text(this, "", 13f, Ui.GREEN, true);
        catchName.setGravity(Gravity.CENTER);
        catchCard.addView(catchName);
        catchCard.addView(catchRarity);
        catchCard.addView(gap(6));
        catchCard.addView(catchWeight);
        catchCard.addView(catchValue);
        catchCard.addView(catchXp);
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        hudLayer.addView(catchCard, clp);
        catchCard.setVisibility(View.INVISIBLE);
    }

    private void startFishing(int mode, int loc, int challengeId) {
        selMode = mode; selLoc = loc; selChallenge = challengeId;
        inGame = true;
        uiLayer.setVisibility(View.GONE);
        hudLayer.setVisibility(View.VISIBLE);
        catchCard.setVisibility(View.INVISIBLE);
        hudBanner.setVisibility(View.INVISIBLE);
        resetTouchControls();
        gameView.queueEvent(() -> {
            if (renderer.getLogic().active) renderer.stopSession();
            renderer.startSession(mode, loc, challengeId);
        });
        ui.removeCallbacks(hudTicker);
        ui.post(hudTicker);
        sound.play(SoundEngine.SFX_CLICK);
    }

    private void leaveFishing() {
        if (!inGame) return;
        sound.play(SoundEngine.SFX_CLICK);
        gameView.queueEvent(() -> {
            GameLogic l = renderer.getLogic();
            if (l.active) {
                l.endSession(state, false);
            } else {
                runOnUiThread(() -> {
                    if (!inGame) return;
                    inGame = false;
                    ui.removeCallbacks(hudTicker);
                    hudLayer.setVisibility(View.GONE);
                    persist();
                    showMainMenu();
                });
            }
        });
    }

    private void updateHud() {
        GameLogic l = renderer.getLogic();
        Definitions.LocationDef loc = Definitions.LOCATIONS[l.location];
        hudTitle.setText(Definitions.MODE_NAMES[l.mode] + "  ·  " + loc.name);
        hudMoney.setText(state.money + " coins");
        int ph = l.phase;
        hudHint.setText(l.hint());

        if (l.timed) {
            int t = Math.max(0, Math.round(l.timeLeft));
            hudTimer.setText(String.format(Locale.US, "Time %d:%02d", t / 60, t % 60));
        } else {
            hudTimer.setText("Caught: " + l.sessionCaught + "   Value: " + l.sessionValue);
        }

        if (l.mode == Definitions.MODE_CHALLENGE && l.challengeId >= 0) {
            Definitions.ChallengeDef ch = Definitions.CHALLENGES[l.challengeId];
            hudObjective.setText(ch.name + ": " + Definitions.challengeDesc(l.challengeId) + "  (" + state.challengeProgress(l.challengeId) + "/" + ch.goal + ")");
        } else if (l.mode == Definitions.MODE_TOURNAMENT) {
            hudObjective.setText("Total value " + l.sessionValue + " / 900 for the top prize");
        } else if (l.mode == Definitions.MODE_RARE) {
            hudObjective.setText("Rare and legendary fish are active.");
        } else {
            hudObjective.setText("Catch " + l.sessionCaught + " fish this session.");
        }

        boolean aiming = ph == GameLogic.PH_AIM;
        powerRow.setVisibility(aiming ? View.VISIBLE : View.GONE);
        if (aiming) powerBar.setProgress(Math.round(l.aimPower * 100));
        boolean fight = ph == GameLogic.PH_FIGHT;
        fightRow.setVisibility(fight ? View.VISIBLE : View.GONE);
        // short reel ticks while the button is held give audio feedback on the pull
        if (fight && l.reelHeld) {
            long now = SystemClock.uptimeMillis();
            if (now - lastReelSfx > 150L) {
                lastReelSfx = now;
                sound.play(SoundEngine.SFX_REEL);
            }
        } else {
            lastReelSfx = 0L;
        }
        boolean reelWasShown = reelBtn.getVisibility() == View.VISIBLE;
        reelBtn.setVisibility(fight ? View.VISIBLE : View.INVISIBLE);
        if (!fight && reelWasShown) {
            setReelPressed(false);
            gameView.queueEvent(() -> renderer.getLogic().setReelHeld(false));
        }
        boolean canMove = inGame && ph == GameLogic.PH_IDLE;
        boolean joyWasShown = joystick.getVisibility() == View.VISIBLE;
        joystick.setVisibility(canMove ? View.VISIBLE : View.INVISIBLE);
        if (!canMove && joyWasShown) {
            joystick.reset();
            gameView.queueEvent(() -> renderer.getLogic().setMoveInput(0f, 0f));
        }
        if (fight) {
            tensionView.setValues(l.tension, l.fightProgress(), true);
            int t = Math.round(l.tension);
            String warn = l.dashActive ? "FISH IS DASHING - RELEASE!" : (t >= 90 ? "TENSION CRITICAL - RELEASE!" : (t <= 14 ? "REEL IN TO TAKE UP SLACK" : ""));
            hudTensionLabel.setText("TENSION " + t + "%   " + warn);
            hudTensionLabel.setTextColor(t >= 90 || l.dashActive ? Ui.RED : (t <= 14 ? Ui.GOLD : Ui.SUB));
        } else {
            tensionView.setValues(0f, 0f, false);
        }
    }

    // ------------------------------------------------------------------ game events (UI thread)

    @Override
    public void onGameEvent(int type, Object data) {
        runOnUiThread(() -> handleGameEvent(type, data));
    }

    private void handleGameEvent(int type, Object data) {
        if (!inGame) return;
        switch (type) {
            case GameLogic.EVT_BITE:
                vibrate(70);
                showBanner("BITE!  TAP THE WATER NOW!", Ui.GOLD, 1400);
                break;
            case GameLogic.EVT_DASH:
                vibrate(40);
                showBanner("FISH DASHING!", Ui.RED, 700);
                break;
            case GameLogic.EVT_CATCH:
                if (data instanceof GameLogic.CatchInfo) showCatchCard((GameLogic.CatchInfo) data);
                break;
            case GameLogic.EVT_LOST:
                vibrate(30);
                showBanner(String.valueOf(data), Ui.RED, 2000);
                break;
            case GameLogic.EVT_END:
                if (data instanceof GameLogic.Summary) {
                    inGame = false;
                    resetTouchControls();
                    ui.removeCallbacks(hudTicker);
                    hudLayer.setVisibility(View.GONE);
                    persist();
                    showSummary((GameLogic.Summary) data);
                }
                break;
            default:
                break;
        }
    }

    private void showBanner(String text, int color, int ms) {
        hudBanner.setText(text);
        hudBanner.setTextColor(color);
        hudBanner.setVisibility(View.VISIBLE);
        ui.removeCallbacks(hideBanner);
        ui.postDelayed(hideBanner, ms);
    }

    private void showCatchCard(GameLogic.CatchInfo info) {
        Definitions.FishSpecies sp = Definitions.FISH[info.species];
        catchName.setText(sp.name);
        catchName.setTextColor(Definitions.RARITY_COLORS[sp.rarity]);
        catchRarity.setText(Definitions.RARITY_NAMES[sp.rarity].toUpperCase(Locale.US) + (info.newRecord ? "  ·  NEW RECORD!" : ""));
        catchRarity.setTextColor(Definitions.RARITY_COLORS[sp.rarity]);
        catchWeight.setText(String.format(Locale.US, "Weight: %.2f kg", info.weightKg));
        catchValue.setText("+ " + info.value + " coins");
        String xp = "+ " + info.xp + " XP";
        if (info.levelUps > 0) xp += "   LEVEL UP! Level " + info.newLevel;
        catchXp.setText(xp);
        catchCard.setVisibility(View.VISIBLE);
        ui.removeCallbacks(hideCatchCard);
        ui.postDelayed(hideCatchCard, 2600);
        persist();
    }

    // ------------------------------------------------------------------ summary

    private void showSummary(GameLogic.Summary s) {
        inGame = false;
        LinearLayout c = col();
        String title = s.mode == Definitions.MODE_TOURNAMENT ? "TOURNAMENT RESULTS"
                : (s.mode == Definitions.MODE_CHALLENGE ? "CHALLENGE RESULTS" : "SESSION SUMMARY");
        c.addView(Ui.title(this, title, 22f));
        c.addView(gap(8));
        LinearLayout stats = card();
        stats.setOrientation(LinearLayout.VERTICAL);
        addStat(stats, "Mode", Definitions.MODE_NAMES[s.mode]);
        addStat(stats, "Location", Definitions.LOCATIONS[s.location].name);
        addStat(stats, "Fish caught", String.valueOf(s.caught));
        addStat(stats, "Fish value", s.value + " coins");
        if (s.mode == Definitions.MODE_TOURNAMENT) {
            String place = s.prize >= 500 ? "1st place!" : (s.prize >= 250 ? "2nd place" : (s.prize >= 100 ? "3rd place" : "No prize this time"));
            addStat(stats, "Result", place);
        }
        if (s.mode == Definitions.MODE_CHALLENGE && s.challengeId >= 0) {
            addStat(stats, "Challenge", s.challengeDone ? "COMPLETED!" : "Not completed");
        }
        addStat(stats, "Prize", s.prize + " coins");
        addStat(stats, "Bonus XP", "+" + s.xpBonus + " XP");
        addStat(stats, "Coins now", String.valueOf(state.money));
        c.addView(stats);
        c.addView(gap(12));
        LinearLayout actions = row();
        final boolean challengeClosed = s.mode == Definitions.MODE_CHALLENGE && s.challengeId >= 0
                && (state.challengeClaimed[s.challengeId] || s.challengeDone);
        final int againMode = challengeClosed ? Definitions.MODE_FREE : s.mode;
        final int againChallenge = challengeClosed ? -1 : s.challengeId;
        TextView again = Ui.button(this, challengeClosed ? "FREE FISHING" : "FISH AGAIN", false, v -> startFishing(againMode, s.location, againChallenge));
        again.setLayoutParams(new LinearLayout.LayoutParams(0, Ui.dp(this, 48), 1f));
        actions.addView(again);
        actions.addView(hgap(10));
        TextView menu = Ui.button(this, "MAIN MENU", true, v -> {
            gameView.queueEvent(() -> renderer.stopSession());
            showMainMenu();
        });
        menu.setLayoutParams(new LinearLayout.LayoutParams(0, Ui.dp(this, 48), 1f));
        actions.addView(menu);
        c.addView(actions);
        setScreen(wrapPanel(c, 0.52f, 460f), SCREEN_SUMMARY);
    }
}
