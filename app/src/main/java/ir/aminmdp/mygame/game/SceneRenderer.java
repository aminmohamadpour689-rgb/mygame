package ir.aminmdp.mygame.game;

import android.opengl.GLES20;
import android.opengl.GLSurfaceView;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.Random;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

import ir.aminmdp.mygame.audio.SoundEngine;
import ir.aminmdp.mygame.engine.Mat4;
import ir.aminmdp.mygame.engine.Mesh;
import ir.aminmdp.mygame.engine.MeshFactory;

/**
 * Renders the lake environment, fish, rod, line and effects,
 * and advances the session simulation on the GL thread.
 */
public class SceneRenderer implements GLSurfaceView.Renderer {

    public interface Listener {
        void onGameEvent(int type, Object data);
    }

    // ---------------------------------------------------------------- shaders

    private static final String VS_MAIN =
            "precision mediump float;\n" +
            "uniform mat4 uMVP; uniform mat4 uModel; uniform vec3 uCamPos;\n" +
            "uniform vec3 uLightDir; uniform vec3 uSunColor; uniform vec3 uAmbient;\n" +
            "uniform vec3 uColorMul; uniform float uEmit;\n" +
            "attribute vec3 aPos; attribute vec3 aNormal; attribute vec3 aColor;\n" +
            "varying vec3 vColor; varying float vFog;\n" +
            "void main(){\n" +
            "  vec4 wp = uModel * vec4(aPos, 1.0);\n" +
            "  vec3 n = normalize((uModel * vec4(aNormal, 0.0)).xyz);\n" +
            "  float ndl = max(dot(n, uLightDir), 0.0);\n" +
            "  float hemi = n.y * 0.5 + 0.5;\n" +
            "  vec3 light = uAmbient + uSunColor * (ndl * 0.85 + hemi * 0.15);\n" +
            "  vColor = aColor * uColorMul * light + aColor * uColorMul * uEmit;\n" +
            "  vFog = distance(wp.xyz, uCamPos);\n" +
            "  gl_Position = uMVP * vec4(aPos, 1.0);\n" +
            "}\n";

    private static final String FS_MAIN =
            "precision mediump float;\n" +
            "varying vec3 vColor; varying float vFog;\n" +
            "uniform vec3 uFogColor; uniform float uFogStart; uniform float uFogDensity;\n" +
            "void main(){\n" +
            "  float f = clamp((vFog - uFogStart) * uFogDensity, 0.0, 1.0);\n" +
            "  gl_FragColor = vec4(mix(vColor, uFogColor, f), 1.0);\n" +
            "}\n";

    private static final String VS_FISH =
            "precision mediump float;\n" +
            "uniform mat4 uMVP; uniform mat4 uModel; uniform vec3 uCamPos;\n" +
            "uniform vec3 uLightDir; uniform vec3 uSunColor; uniform vec3 uAmbient;\n" +
            "uniform vec3 uColorMul; uniform float uEmit;\n" +
            "uniform float uPhase; uniform float uWiggle;\n" +
            "attribute vec3 aPos; attribute vec3 aNormal; attribute vec3 aColor;\n" +
            "varying vec3 vColor; varying float vFog;\n" +
            "void main(){\n" +
            "  vec3 p = aPos;\n" +
            "  float bend = clamp((0.35 - aPos.x) * 1.5, 0.0, 1.3);\n" +
            "  p.z += sin(uPhase + aPos.x * 6.0) * uWiggle * bend;\n" +
            "  p.y += sin(uPhase * 0.5 + aPos.x * 3.0) * uWiggle * bend * 0.15;\n" +
            "  vec4 wp = uModel * vec4(p, 1.0);\n" +
            "  vec3 n = normalize((uModel * vec4(aNormal, 0.0)).xyz);\n" +
            "  float ndl = max(dot(n, uLightDir), 0.0);\n" +
            "  float hemi = n.y * 0.5 + 0.5;\n" +
            "  vec3 light = uAmbient + uSunColor * (ndl * 0.85 + hemi * 0.15);\n" +
            "  vColor = aColor * uColorMul * light + aColor * uColorMul * uEmit;\n" +
            "  vFog = distance(wp.xyz, uCamPos);\n" +
            "  gl_Position = uMVP * vec4(p, 1.0);\n" +
            "}\n";

    private static final String VS_SKY =
            "precision highp float;\n" +
            "attribute vec2 aPos; varying vec2 vNdc;\n" +
            "void main(){ vNdc = aPos; gl_Position = vec4(aPos, 0.999, 1.0); }\n";

    private static final String FS_SKY =
            "precision highp float;\n" +
            "varying vec2 vNdc;\n" +
            "uniform vec3 uForward, uRight, uUp;\n" +
            "uniform float uTanHalfFov, uAspect, uTime, uNight, uCloud;\n" +
            "uniform vec3 uZenith, uHorizon, uSunDir, uSunColor, uMoonDir, uCloudColor;\n" +
            "void main(){\n" +
            "  vec3 dir = normalize(uForward + uRight * vNdc.x * uTanHalfFov * uAspect + uUp * vNdc.y * uTanHalfFov);\n" +
            "  float h = max(dir.y, 0.0);\n" +
            "  vec3 col = mix(uHorizon, uZenith, pow(h, 0.55));\n" +
            "  col = mix(col, uHorizon, smoothstep(0.0, -0.18, dir.y));\n" +
            "  float sd = max(dot(dir, uSunDir), 0.0);\n" +
            "  col += uSunColor * (pow(sd, 900.0) * 3.0 + pow(sd, 60.0) * 0.45 + pow(sd, 8.0) * 0.10);\n" +
            "  if (uNight > 0.01 && dir.y > 0.0) {\n" +
            "    vec3 p = dir * 220.0; vec3 ip = floor(p);\n" +
            "    float hs = fract(sin(dot(ip, vec3(12.9898, 78.233, 37.719))) * 43758.5453);\n" +
            "    float star = step(0.9970, hs) * (0.55 + 0.45 * sin(uTime * 2.0 + hs * 40.0));\n" +
            "    col += vec3(star) * uNight * smoothstep(0.0, 0.22, dir.y);\n" +
            "  }\n" +
            "  float md = max(dot(dir, uMoonDir), 0.0);\n" +
            "  col += vec3(0.86, 0.90, 1.0) * (smoothstep(0.9984, 0.9991, md) * 1.3 + pow(md, 400.0) * 0.18) * uNight;\n" +
            "  if (uCloud > 0.01 && dir.y > -0.02) {\n" +
            "    vec2 cuv = dir.xz / max(dir.y + 0.18, 0.06) * 1.1 + vec2(uTime * 0.012, uTime * 0.005);\n" +
            "    float n = sin(cuv.x * 1.7 + sin(cuv.y * 1.3)) * 0.5 + 0.5;\n" +
            "    n = n * 0.55 + (sin(cuv.y * 2.9 + sin(cuv.x * 2.1 + 1.7)) * 0.5 + 0.5) * 0.45;\n" +
            "    n += sin(cuv.x * 4.3 - cuv.y * 3.1 + 1.0) * 0.08;\n" +
            "    float c = smoothstep(0.62 - uCloud * 0.42, 0.96, n) * uCloud * smoothstep(0.0, 0.10, dir.y);\n" +
            "    col = mix(col, uCloudColor, c * 0.9);\n" +
            "  }\n" +
            "  gl_FragColor = vec4(col, 1.0);\n" +
            "}\n";

    private static final String VS_WATER =
            "precision mediump float;\n" +
            "uniform mat4 uMVP; uniform vec3 uCamPos; uniform float uTime;\n" +
            "attribute vec3 aPos;\n" +
            "varying vec3 vWorld; varying vec3 vNormal; varying float vFog;\n" +
            "void main(){\n" +
            "  vec2 p = aPos.xz;\n" +
            "  float h = 0.10 * sin(p.x * 0.35 + uTime * 1.3) + 0.08 * sin(p.y * 0.42 - uTime * 1.1 + p.x * 0.13)\n" +
            "          + 0.05 * sin((p.x + p.y) * 0.8 + uTime * 1.7);\n" +
            "  float dx = 0.10 * 0.35 * cos(p.x * 0.35 + uTime * 1.3) + 0.08 * 0.13 * cos(p.y * 0.42 - uTime * 1.1 + p.x * 0.13)\n" +
            "          + 0.05 * 0.8 * cos((p.x + p.y) * 0.8 + uTime * 1.7);\n" +
            "  float dz = 0.08 * 0.42 * cos(p.y * 0.42 - uTime * 1.1 + p.x * 0.13) + 0.05 * 0.8 * cos((p.x + p.y) * 0.8 + uTime * 1.7);\n" +
            "  vec3 n = normalize(vec3(-dx * 2.2, 1.0, -dz * 2.2));\n" +
            "  vec3 wp = vec3(aPos.x, h, aPos.z);\n" +
            "  vWorld = wp; vNormal = n;\n" +
            "  vFog = distance(wp, uCamPos);\n" +
            "  gl_Position = uMVP * vec4(wp, 1.0);\n" +
            "}\n";

    private static final String FS_WATER =
            "precision mediump float;\n" +
            "varying vec3 vWorld; varying vec3 vNormal; varying float vFog;\n" +
            "uniform vec3 uCamPos, uSunDir, uSunColor, uAmbient, uHorizon, uWaterDeep, uWaterShallow, uFogColor;\n" +
            "uniform float uFogStart, uFogDensity, uTime, uRain;\n" +
            "uniform vec2 uRipplePos; uniform float uRippleAmt;\n" +
            "void main(){\n" +
            "  vec3 N = normalize(vNormal);\n" +
            "  vec3 V = normalize(uCamPos - vWorld);\n" +
            "  float ndv = max(dot(N, V), 0.0);\n" +
            "  float fres = pow(1.0 - ndv, 3.0);\n" +
            "  float r = length(vWorld.xz - vec2(0.0, -3.0));\n" +
            "  float shallow = smoothstep(34.0, 16.0, r);\n" +
            "  vec3 base = mix(uWaterDeep, uWaterShallow, shallow * 0.7 + 0.08) * (uAmbient + uSunColor * 0.45);\n" +
            "  vec3 H = normalize(V + uSunDir);\n" +
            "  float ndh = max(dot(N, H), 0.0);\n" +
            "  float spec = pow(ndh, 220.0) * 2.0 + pow(ndh, 26.0) * 0.14;\n" +
            "  vec3 col = mix(base, uHorizon, fres * 0.8) + uSunColor * spec;\n" +
            "  float rd = length(vWorld.xz - uRipplePos);\n" +
            "  float ring = sin(rd * 8.0 - uTime * 5.0) * exp(-rd * 0.85);\n" +
            "  col += (uSunColor * 0.55 + vec3(0.22)) * ring * uRippleAmt * smoothstep(0.08, 0.4, rd);\n" +
            "  if (uRain > 0.01) {\n" +
            "    float rip = sin(vWorld.x * 7.0 + uTime * 9.0) * sin(vWorld.z * 6.3 - uTime * 8.0);\n" +
            "    col += vec3(0.12) * max(rip, 0.0) * uRain;\n" +
            "  }\n" +
            "  float alpha = clamp(mix(0.93, 0.60, shallow) + fres * 0.28, 0.5, 0.98);\n" +
            "  float fog = clamp((vFog - uFogStart) * uFogDensity, 0.0, 1.0);\n" +
            "  col = mix(col, uFogColor, fog);\n" +
            "  gl_FragColor = vec4(col, alpha);\n" +
            "}\n";

    private static final String VS_POINT =
            "precision mediump float;\n" +
            "uniform mat4 uMVP; uniform float uSize;\n" +
            "attribute vec3 aPos; attribute vec4 aColor; attribute float aSize; varying vec4 vColor;\n" +
            "void main(){\n" +
            "  gl_Position = uMVP * vec4(aPos, 1.0);\n" +
            "  gl_PointSize = clamp(uSize * aSize * 6.0 / max(gl_Position.w, 0.1), 1.0, 64.0);\n" +
            "  vColor = aColor;\n" +
            "}\n";

    private static final String FS_POINT =
            "precision mediump float; varying vec4 vColor;\n" +
            "void main(){\n" +
            "  vec2 pc = gl_PointCoord - 0.5;\n" +
            "  if (dot(pc, pc) > 0.25) discard;\n" +
            "  gl_FragColor = vColor;\n" +
            "}\n";

    private static final String VS_LINE =
            "precision mediump float;\n" +
            "uniform mat4 uMVP; attribute vec3 aPos;\n" +
            "void main(){ gl_Position = uMVP * vec4(aPos, 1.0); }\n";

    private static final String FS_LINE =
            "precision mediump float; uniform vec4 uColor;\n" +
            "void main(){ gl_FragColor = uColor; }\n";

    // ---------------------------------------------------------------- fields

    private static final int MAX_PARTICLES = 360;
    private static final float DAY_LENGTH = 300f;

    // constant palette tables (kept static so the render loop does not allocate per frame)
    private static final float[] ZEN_DAY = {0.16f, 0.40f, 0.80f};
    private static final float[] HOR_DAY = {0.70f, 0.85f, 0.95f};
    private static final float[] ZEN_NIGHT = {0.015f, 0.025f, 0.075f};
    private static final float[] HOR_NIGHT = {0.055f, 0.090f, 0.18f};
    private static final float[] ZEN_SET = {0.26f, 0.28f, 0.58f};
    private static final float[] HOR_SET = {0.98f, 0.52f, 0.28f};
    private static final float[][] OVERCAST = {{0.42f, 0.46f, 0.52f}, {0.62f, 0.66f, 0.70f}};
    private static final float[] SUN_WARM = {1.0f, 0.58f, 0.32f};
    private static final float[] SUN_WHITE = {1.0f, 0.95f, 0.86f};
    private static final float[] MOON_COL = {0.24f, 0.32f, 0.58f};

    private final GameLogic logic;
    private Listener listener;
    private SoundEngine sound;
    private GameState state;
    private boolean menuMode = true;
    private boolean glReady = false;   // GL programs and base meshes exist
    private float pointScale = 2.5f;
    private int quality = 1;

    private int pMain, pFish, pSky, pWater, pPoint, pLine;
    // main uniforms
    private int mMVP, mModel, mCamPos, mLightDir, mSunColor, mAmbient, mColorMul, mEmit, mFogColor, mFogStart, mFogDensity;
    private int fMVP, fModel, fCamPos, fLightDir, fSunColor, fAmbient, fColorMul, fEmit, fPhase, fWiggle, fFogColor, fFogStart, fFogDensity;
    private int sForward, sRight, sUp, sTanHalfFov, sAspect, sTime, sNight, sCloud, sZenith, sHorizon, sSunDir, sSunColor, sMoonDir, sCloudColor;
    private int wMVP, wModel, wCamPos, wTime, wSunDir, wSunColor, wAmbient, wHorizon, wWaterDeep, wWaterShallow, wFogColor, wFogStart, wFogDensity, wRain, wRipplePos, wRippleAmt;
    private int ptMVP, ptSize, lnMVP, lnColor;
    private int aMainPos, aMainNormal, aMainColor, aFishPos, aFishNormal, aFishColor, aSkyPos, aWaterPos, aPointPos, aPointColor, aLinePos;

    // meshes
    private Mesh box, cyl, cone, sphere, waterMesh, terrainMesh, vegMesh, dockMesh;
    private final Mesh[] fishMeshes = new Mesh[Definitions.FISH.length];
    private final float[][] fishWiggle = new float[Definitions.FISH.length][2];

    // environment
    private int curLoc = 0;
    private final Random rnd = new Random(7);
    private float time = 0f;
    private float dayPhase = 0.10f;
    private float dayTime = 0f;
    private int weather = 0;
    private float weatherTimer = 40f;
    private float cloudiness = 0.1f, rainAmt = 0f;
    private float fogStart = 42f, fogDensity = 0.006f;
    private final float[] fogColor = {0.72f, 0.82f, 0.90f};
    private final float[] zenith = new float[3], horizon = new float[3];
    private final float[] sunDir = new float[3], moonDir = new float[3], lightDir = new float[3];
    private final float[] sunCol = new float[3], ambCol = new float[3];
    private final float[] waterDeep = new float[3], waterShallow = new float[3];
    private float nightFactor = 0f;
    private float cloudLight = 1f;
    private float horizonGlow = 0f;
    private float dayFactor = 1f;

    // camera
    private float aspect = 1.777f;
    private final float[] camEye = new float[3], camFwd = new float[3], camRight = new float[3], camUp = new float[3];
    private final Mat4 proj = new Mat4(), view = new Mat4(), vp = new Mat4();
    private final Mat4 tmpA = new Mat4(), tmpB = new Mat4(), tmpC = new Mat4(), tmpModel = new Mat4(), tmpMVP = new Mat4();
    private float fovDeg = 58f;
    private float attractT = 0f;
    private float menuCamT = 0f;

    // particles
    private final float[] px = new float[MAX_PARTICLES], py = new float[MAX_PARTICLES], pz = new float[MAX_PARTICLES];
    private final float[] pvx = new float[MAX_PARTICLES], pvy = new float[MAX_PARTICLES], pvz = new float[MAX_PARTICLES];
    private final float[] plife = new float[MAX_PARTICLES], pmax = new float[MAX_PARTICLES];
    private final float[] pcr = new float[MAX_PARTICLES], pcg = new float[MAX_PARTICLES], pcb = new float[MAX_PARTICLES], psz = new float[MAX_PARTICLES];
    private int particleCount = 0;
    private int particleCursor = 0;
    private FloatBuffer pointBuffer;
    private FloatBuffer lineBuffer;
    private FloatBuffer skyBuffer;
    private final float[] linePts = new float[64 * 3];

    public SceneRenderer(GameState state, SoundEngine sound, Listener listener) {
        this.state = state;
        this.sound = sound;
        this.listener = listener;
        this.logic = new GameLogic((type, data) -> onLogicEvent(type, data));
        this.quality = state.quality;
    }

    public GameLogic getLogic() { return logic; }

    public void setListener(Listener l) { this.listener = l; }

    public void setPointScale(float s) { this.pointScale = s; }

    public void setMenuMode(boolean m) {
        if (menuMode == m) return;
        menuMode = m;
        if (m) {
            logic.prepareMenuSchool(state, curLoc);
        }
    }

    public void setQuality(int q) {
        quality = (int) clamp(q, 0, 2);
        state.quality = quality;
    }

    public void setLocation(int loc) {
        if (!glReady) {
            // called from the UI before the GL surface exists: remember it for onSurfaceCreated
            curLoc = loc;
            if (!logic.active) logic.prepareMenuSchool(state, loc);
            return;
        }
        if (loc == curLoc && terrainMesh != null) return;
        buildLocation(loc);
        if (!logic.active) logic.prepareMenuSchool(state, loc);
    }

    public void startSession(int mode, int loc, int challengeId) {
        if (!glReady) {
            curLoc = loc;
        } else if (loc != curLoc) {
            buildLocation(loc);
        }
        menuMode = false;
        dayTime = 0f;
        weather = Definitions.LOCATIONS[loc].weatherDefault;
        weatherTimer = 45f + rnd.nextFloat() * 30f;
        logic.startSession(mode, loc, challengeId, state);
    }

    public void stopSession() {
        logic.stopSession();
        menuMode = true;
        logic.prepareMenuSchool(state, curLoc);
    }

    // ---------------------------------------------------------------- GL setup

    private static int compile(int type, String src) {
        int sh = GLES20.glCreateShader(type);
        GLES20.glShaderSource(sh, src);
        GLES20.glCompileShader(sh);
        java.nio.IntBuffer ok = java.nio.IntBuffer.allocate(1);
        GLES20.glGetShaderiv(sh, GLES20.GL_COMPILE_STATUS, ok);
        if (ok.get(0) == 0) {
            String log = GLES20.glGetShaderInfoLog(sh);
            GLES20.glDeleteShader(sh);
            throw new RuntimeException("Shader compile failed: " + log);
        }
        return sh;
    }

    private static int program(String vs, String fs) {
        int v = compile(GLES20.GL_VERTEX_SHADER, vs);
        int f = compile(GLES20.GL_FRAGMENT_SHADER, fs);
        int p = GLES20.glCreateProgram();
        GLES20.glAttachShader(p, v);
        GLES20.glAttachShader(p, f);
        GLES20.glBindAttribLocation(p, 0, "aPos");
        GLES20.glBindAttribLocation(p, 1, "aNormal");
        GLES20.glBindAttribLocation(p, 2, "aColor");
        GLES20.glBindAttribLocation(p, 3, "aSize");
        GLES20.glLinkProgram(p);
        java.nio.IntBuffer ok = java.nio.IntBuffer.allocate(1);
        GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok);
        if (ok.get(0) == 0) {
            String log = GLES20.glGetProgramInfoLog(p);
            GLES20.glDeleteProgram(p);
            throw new RuntimeException("Program link failed: " + log);
        }
        GLES20.glDeleteShader(v);
        GLES20.glDeleteShader(f);
        return p;
    }

    private static int ul(int p, String name) { return GLES20.glGetUniformLocation(p, name); }

    @Override
    public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        GLES20.glClearColor(0.7f, 0.8f, 0.9f, 1f);
        GLES20.glDisable(GLES20.GL_CULL_FACE);
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);
        GLES20.glDepthFunc(GLES20.GL_LEQUAL);

        pMain = program(VS_MAIN, FS_MAIN);
        mMVP = ul(pMain, "uMVP"); mModel = ul(pMain, "uModel"); mCamPos = ul(pMain, "uCamPos");
        mLightDir = ul(pMain, "uLightDir"); mSunColor = ul(pMain, "uSunColor"); mAmbient = ul(pMain, "uAmbient");
        mColorMul = ul(pMain, "uColorMul"); mEmit = ul(pMain, "uEmit");
        mFogColor = ul(pMain, "uFogColor"); mFogStart = ul(pMain, "uFogStart"); mFogDensity = ul(pMain, "uFogDensity");
        aMainPos = 0; aMainNormal = 1; aMainColor = 2;

        pFish = program(VS_FISH, FS_MAIN);
        fMVP = ul(pFish, "uMVP"); fModel = ul(pFish, "uModel"); fCamPos = ul(pFish, "uCamPos");
        fLightDir = ul(pFish, "uLightDir"); fSunColor = ul(pFish, "uSunColor"); fAmbient = ul(pFish, "uAmbient");
        fColorMul = ul(pFish, "uColorMul"); fEmit = ul(pFish, "uEmit");
        fPhase = ul(pFish, "uPhase"); fWiggle = ul(pFish, "uWiggle");
        fFogColor = ul(pFish, "uFogColor"); fFogStart = ul(pFish, "uFogStart"); fFogDensity = ul(pFish, "uFogDensity");

        pSky = program(VS_SKY, FS_SKY);
        sForward = ul(pSky, "uForward"); sRight = ul(pSky, "uRight"); sUp = ul(pSky, "uUp");
        sTanHalfFov = ul(pSky, "uTanHalfFov"); sAspect = ul(pSky, "uAspect"); sTime = ul(pSky, "uTime");
        sNight = ul(pSky, "uNight"); sCloud = ul(pSky, "uCloud"); sZenith = ul(pSky, "uZenith");
        sHorizon = ul(pSky, "uHorizon"); sSunDir = ul(pSky, "uSunDir"); sSunColor = ul(pSky, "uSunColor");
        sMoonDir = ul(pSky, "uMoonDir"); sCloudColor = ul(pSky, "uCloudColor");

        pWater = program(VS_WATER, FS_WATER);
        wMVP = ul(pWater, "uMVP"); wCamPos = ul(pWater, "uCamPos"); wTime = ul(pWater, "uTime");
        wSunDir = ul(pWater, "uSunDir"); wSunColor = ul(pWater, "uSunColor"); wAmbient = ul(pWater, "uAmbient");
        wHorizon = ul(pWater, "uHorizon"); wWaterDeep = ul(pWater, "uWaterDeep"); wWaterShallow = ul(pWater, "uWaterShallow");
        wFogColor = ul(pWater, "uFogColor"); wFogStart = ul(pWater, "uFogStart"); wFogDensity = ul(pWater, "uFogDensity");
        wRain = ul(pWater, "uRain");
        wRipplePos = ul(pWater, "uRipplePos");
        wRippleAmt = ul(pWater, "uRippleAmt");

        pPoint = program(VS_POINT, FS_POINT);
        ptMVP = ul(pPoint, "uMVP"); ptSize = ul(pPoint, "uSize");

        pLine = program(VS_LINE, FS_LINE);
        lnMVP = ul(pLine, "uMVP"); lnColor = ul(pLine, "uColor");

        // meshes
        box = MeshFactory.box();
        cyl = MeshFactory.cylinder(10);
        cone = MeshFactory.cone(8);
        sphere = MeshFactory.sphere(10, 12);
        waterMesh = MeshFactory.waterGrid(120f, 84);
        for (int i = 0; i < Definitions.FISH.length; i++) {
            Definitions.FishSpecies sp = Definitions.FISH[i];
            fishMeshes[i] = MeshFactory.fish(sp.back, sp.belly, sp.fin, sp.stripe, sp.stripeAmt);
        }
        skyBuffer = ByteBuffer.allocateDirect(8 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        skyBuffer.put(MeshFactory.fullscreenQuad());
        skyBuffer.position(0);
        pointBuffer = ByteBuffer.allocateDirect(MAX_PARTICLES * 8 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        lineBuffer = ByteBuffer.allocateDirect(64 * 3 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();

        glReady = true;
        buildLocation(curLoc);
        // keep an active fishing session when the GL surface is recreated (resume after background)
        if (!logic.active) logic.prepareMenuSchool(state, curLoc);
    }

    @Override
    public void onSurfaceChanged(GL10 gl, int width, int height) {
        GLES20.glViewport(0, 0, width, height);
        aspect = height > 0 ? (float) width / height : 1.777f;
    }

    // ---------------------------------------------------------------- world build

    private float terrainHeight(float x, float z, Definitions.LocationDef loc) {
        float cx = 0f, cz = -3f;
        float r = (float) Math.sqrt(x * x + (z - cz) * (z - cz));
        float shore = GameLogic.LAKE_R + 0.5f;
        if (r < shore) {
            float t = clamp((shore - r) / 9f, 0f, 1f);
            float depth = -4.4f * t;
            // ripples on the bottom
            depth += 0.15f * (float) Math.sin(x * 0.6f) * (float) Math.cos(z * 0.5f);
            return Math.min(depth, -0.15f);
        }
        float h = 0.25f + (r - shore) * 0.015f;
        float hillMask = smoothstep(shore + 1.5f, shore + 20f, r);
        float n = (float) (Math.sin(x * 0.07 + 1.3) * Math.cos(z * 0.065 + 0.4) * 2.2
                + Math.sin(x * 0.17 + z * 0.13) * 0.9 + Math.sin(x * 0.31 - z * 0.27 + 2.1) * 0.35);
        h += hillMask * (4.2f + n);
        if (r > 80f) {
            float m = smoothstep(80f, 138f, r);
            float ridge = 0.55f + 0.45f * (float) (Math.sin(x * 0.05 + 0.7) * Math.cos(z * 0.045 - 0.5));
            float ridge2 = 0.5f + 0.5f * (float) (Math.sin(x * 0.13 - 0.4) * Math.sin(z * 0.11 + 1.1));
            h += loc.mountain * m * (30f + 42f * ridge + 14f * ridge2);
        }
        return h;
    }

    private void buildLocation(int locId) {
        curLoc = locId;
        final Definitions.LocationDef loc = Definitions.LOCATIONS[locId];

        terrainMesh = MeshFactory.terrain(170f, 88, (x, z) -> terrainHeight(x, z, loc),
                (x, z, h, out) -> {
                    float[] sand = loc.groundB;
                    float[] grass = loc.groundA;
                    float[] rock = loc.rock;
                    float n = (float) (Math.sin(x * 0.21 + 0.5) * Math.cos(z * 0.19 + 1.7) * 0.5 + 0.5);
                    if (h < 0.05f) {
                        float k = clamp(0.55f + h * 0.04f, 0.42f, 0.6f);
                        out[0] = sand[0] * k; out[1] = sand[1] * k; out[2] = sand[2] * k;
                    } else {
                        float g = smoothstep(0.3f, 2.2f, h);
                        out[0] = sand[0] + (grass[0] - sand[0]) * g;
                        out[1] = sand[1] + (grass[1] - sand[1]) * g;
                        out[2] = sand[2] + (grass[2] - sand[2]) * g;
                        // vary grass tone
                        float v = 0.86f + 0.26f * n;
                        out[0] *= v; out[1] *= v; out[2] *= v;
                        // rock on steep / high ground
                        float rk = smoothstep(14f, 30f, h);
                        out[0] += (rock[0] - out[0]) * rk;
                        out[1] += (rock[1] - out[1]) * rk;
                        out[2] += (rock[2] - out[2]) * rk;
                        // snow caps
                        float snowLine = 34f - loc.snow * 26f;
                        float sn = smoothstep(snowLine, snowLine + 10f, h) * Math.max(loc.snow, 0.55f);
                        out[0] += (0.93f - out[0]) * sn;
                        out[1] += (0.95f - out[1]) * sn;
                        out[2] += (0.98f - out[2]) * sn;
                    }
                });

        // vegetation: trees, rocks, reeds and lily pads merged into one mesh
        MeshFactory.Builder vb = new MeshFactory.Builder();
        Random r = new Random(100 + locId);
        int treeTries = (int) (170 * loc.trees);
        for (int i = 0; i < treeTries && vb.vertexCount() < 6000; i++) {
            double a = r.nextDouble() * Math.PI * 2;
            float rad = 37f + r.nextFloat() * 46f;
            float x = (float) (Math.cos(a) * rad);
            float z = (float) (Math.sin(a) * rad) - 3f;
            if (Math.abs(x) < 5f && z > 2f && z < 22f) continue; // keep the dock area clear
            float h = terrainHeight(x, z, loc);
            if (h < 0.35f || h > 30f) continue;
            float th = 2.0f + r.nextFloat() * 1.8f;
            float tw = 0.28f + r.nextFloat() * 0.2f;
            float brown = 0.85f + r.nextFloat() * 0.25f;
            MeshFactory.append(vb, box, Mat4.multiply(Mat4.translation(x, h + th * 0.5f - 0.1f, z), Mat4.scale(tw, th, tw)),
                    0.34f * brown, 0.23f * brown, 0.14f * brown);
            float fh = 3.2f + r.nextFloat() * 2.2f;
            float fw = 1.7f + r.nextFloat() * 1.3f;
            float g = 0.78f + r.nextFloat() * 0.4f;
            float fr = (0.11f + r.nextFloat() * 0.06f) * g;
            float fg = (0.36f + r.nextFloat() * 0.12f) * g;
            float fb = (0.16f + r.nextFloat() * 0.06f) * g;
            float sn = loc.snow * 0.6f;
            fr += (0.88f - fr) * sn; fg += (0.92f - fg) * sn; fb += (0.96f - fb) * sn;
            MeshFactory.append(vb, cone, Mat4.multiply(Mat4.translation(x, h + th + fh * 0.5f - 0.3f, z), Mat4.scale(fw, fh, fw)),
                    fr, fg, fb);
            float fh2 = fh * 0.62f;
            MeshFactory.append(vb, cone, Mat4.multiply(Mat4.translation(x, h + th + fh * 0.92f, z), Mat4.scale(fw * 0.68f, fh2, fw * 0.68f)),
                    fr * 1.1f, fg * 1.1f, fb * 1.1f);
        }
        int rockTries = 70;
        for (int i = 0; i < rockTries && vb.vertexCount() < 6222; i++) {
            double a = r.nextDouble() * Math.PI * 2;
            float rad = 35f + r.nextFloat() * 30f;
            float x = (float) (Math.cos(a) * rad);
            float z = (float) (Math.sin(a) * rad) - 3f;
            if (Math.abs(x) < 4.5f && z > 2f && z < 22f) continue;
            float h = terrainHeight(x, z, loc);
            if (h < -0.4f) continue;
            float sx = 0.7f + r.nextFloat() * 1.9f, sy = 0.4f + r.nextFloat() * 1.1f, sz = 0.7f + r.nextFloat() * 1.9f;
            float tone = 0.8f + r.nextFloat() * 0.3f;
            Mat4 m = Mat4.multiply(Mat4.translation(x, h + sy * 0.15f, z),
                    Mat4.multiply(Mat4.rotY(r.nextFloat() * 6.28f), Mat4.scale(sx, sy, sz)));
            float sn = loc.snow * 0.5f;
            float rr = loc.rock[0] * tone, rg = loc.rock[1] * tone, rb = loc.rock[2] * tone;
            MeshFactory.append(vb, sphere, m, rr + (0.9f - rr) * sn, rg + (0.93f - rg) * sn, rb + (0.96f - rb) * sn);
        }
        // reeds along the shoreline
        int reedClusters = 26;
        for (int i = 0; i < reedClusters && vb.vertexCount() < 6333; i++) {
            double a = r.nextDouble() * Math.PI * 2;
            float rad = 33.6f + r.nextFloat() * 2.0f;
            float cxr = (float) (Math.cos(a) * rad), czr = (float) (Math.sin(a) * rad) - 3f;
            if (Math.abs(cxr) < 4f && czr > 1f && czr < 23f) continue; // keep the dock area clear
            int stalks = 3 + r.nextInt(3);
            for (int s = 0; s < stalks; s++) {
                float x = cxr + (r.nextFloat() - 0.5f) * 0.9f;
                float z = czr + (r.nextFloat() - 0.5f) * 0.9f;
                float base = terrainHeight(x, z, loc);
                if (base < -0.4f) continue;
                float hgt = 1.2f + r.nextFloat() * 1.3f;
                float tone = 0.75f + r.nextFloat() * 0.35f;
                float snowK = 1f - loc.snow * 0.55f;
                MeshFactory.append(vb, cone,
                        Mat4.multiply(Mat4.translation(x, base + hgt * 0.5f, z), Mat4.scale(0.14f, hgt, 0.14f)),
                        0.40f * tone * snowK, 0.52f * tone * snowK, 0.20f * tone * snowK);
                if (r.nextFloat() < 0.35f) {
                    MeshFactory.append(vb, MeshFactory.cylinder(5),
                            Mat4.multiply(Mat4.translation(x, base + hgt * 0.92f, z), Mat4.scale(0.10f, 0.28f, 0.10f)),
                            0.34f, 0.24f, 0.14f);
                }
            }
        }
        // lily pads floating near the shore
        int lilyCount = loc.snow > 0.6f ? 0 : 26;
        for (int i = 0; i < lilyCount && vb.vertexCount() < 6555; i++) {
            double a = r.nextDouble() * Math.PI * 2;
            float rad = 27.5f + r.nextFloat() * 4.2f;
            float lx = (float) (Math.cos(a) * rad), lz = (float) (Math.sin(a) * rad) - 3f;
            if (Math.abs(lx) < 3f && lz > 2f && lz < 20f) continue;
            float pad = 0.55f + r.nextFloat() * 0.55f;
            float tone = 0.8f + r.nextFloat() * 0.35f;
            Mat4 lm = Mat4.multiply(Mat4.translation(lx, 0.045f, lz),
                    Mat4.multiply(Mat4.rotY(r.nextFloat() * 6.28f), Mat4.scale(pad, 0.03f, pad)));
            MeshFactory.append(vb, MeshFactory.cylinder(8), lm, 0.16f * tone, 0.38f * tone, 0.16f * tone);
            if (r.nextFloat() < 0.22f) {
                float fs = 0.14f + r.nextFloat() * 0.08f;
                MeshFactory.append(vb, sphere,
                        Mat4.multiply(Mat4.translation(lx, 0.10f, lz), Mat4.scale(fs, fs * 0.7f, fs)),
                        0.95f, 0.72f, 0.82f);
            }
        }
        vegMesh = vb.build();

        // dock
        MeshFactory.Builder db = new MeshFactory.Builder();
        for (int i = 0; i < 27; i++) {
            float z = 5.5f + i * 0.52f;
            float tone = 0.9f + ((i % 3 == 0) ? 0.12f : 0f) + r.nextFloat() * 0.08f;
            MeshFactory.append(db, box, Mat4.multiply(Mat4.translation(0f, 0.66f, z), Mat4.scale(3.3f, 0.12f, 0.46f)),
                    0.46f * tone, 0.33f * tone, 0.20f * tone);
        }
        for (int s = -1; s <= 1; s += 2) {
            MeshFactory.append(db, box, Mat4.multiply(Mat4.translation(s * 1.42f, 0.54f, 12.3f), Mat4.scale(0.18f, 0.20f, 14.2f)),
                    0.30f, 0.21f, 0.13f);
            for (float z : new float[]{6.2f, 9.4f, 12.6f, 15.8f, 18.6f}) {
                MeshFactory.append(db, box, Mat4.multiply(Mat4.translation(s * 1.5f, -1.9f, z), Mat4.scale(0.24f, 5.3f, 0.24f)),
                        0.28f, 0.19f, 0.12f);
            }
            // hand rails
            MeshFactory.append(db, box, Mat4.multiply(Mat4.translation(s * 1.55f, 1.72f, 12.3f), Mat4.scale(0.10f, 0.10f, 14.0f)),
                    0.40f, 0.28f, 0.17f);
            for (float z : new float[]{6.2f, 9.4f, 12.6f, 15.8f, 18.6f}) {
                MeshFactory.append(db, box, Mat4.multiply(Mat4.translation(s * 1.55f, 1.2f, z), Mat4.scale(0.11f, 1.05f, 0.11f)),
                        0.36f, 0.25f, 0.15f);
            }
        }
        dockMesh = db.build();

        dayTime = 0f;
        weather = loc.weatherDefault;
        weatherTimer = 45f + rnd.nextFloat() * 30f;
    }

    // ---------------------------------------------------------------- frame

    @Override
    public void onDrawFrame(GL10 gl) {
        float now = System.nanoTime() * 1e-9f;
        if (lastFrameTime == 0f) lastFrameTime = now;
        float dt = now - lastFrameTime;
        lastFrameTime = now;
        if (dt < 0f) dt = 0f;
        if (dt > 0.05f) dt = 0.05f;
        time += dt;
        logic.bobberBob = time;

        updateEnvironment(dt);

        if (logic.active) {
            logic.update(dt, state);
        } else {
            logic.updateMenuAmbient(dt);
            attractT += dt;
        }
        if (sound != null) sound.setRain(rainAmt);

        updateCamera(dt);
        updateRodTip();
        updateParticles(dt);

        drawFrame();
    }

    private float lastFrameTime = 0f;

    private void updateEnvironment(float dt) {
        Definitions.LocationDef loc = Definitions.LOCATIONS[curLoc];
        if (loc.night) {
            dayPhase = 0.75f;
        } else {
            dayTime += dt;
            dayPhase = (0.10f + dayTime / DAY_LENGTH) % 1f;
        }
        // weather changes slowly
        weatherTimer -= dt;
        if (weatherTimer <= 0f) {
            weatherTimer = 55f + rnd.nextFloat() * 55f;
            float roll = rnd.nextFloat();
            if (loc.weatherDefault == Definitions.WEATHER_SUNNY) {
                weather = roll < 0.58f ? Definitions.WEATHER_SUNNY : (roll < 0.88f ? Definitions.WEATHER_CLOUDY : Definitions.WEATHER_RAIN);
            } else if (loc.weatherDefault == Definitions.WEATHER_CLOUDY) {
                weather = roll < 0.5f ? Definitions.WEATHER_CLOUDY : (roll < 0.82f ? Definitions.WEATHER_SUNNY : Definitions.WEATHER_RAIN);
            } else {
                weather = roll < 0.6f ? Definitions.WEATHER_RAIN : Definitions.WEATHER_CLOUDY;
            }
        }
        float targetCloud = weather == Definitions.WEATHER_SUNNY ? 0.06f : (weather == Definitions.WEATHER_CLOUDY ? 0.82f : 1.0f);
        float targetRain = weather == Definitions.WEATHER_RAIN ? 1.0f : 0f;
        cloudiness += (targetCloud - cloudiness) * Math.min(1f, dt * 0.45f);
        rainAmt += (targetRain - rainAmt) * Math.min(1f, dt * 0.55f);

        float ang = dayPhase * 6.2832f;
        float se = (float) Math.sin(ang);
        float ce = (float) Math.cos(ang);
        float sl = (float) Math.sqrt(ce * ce * 0.72f + se * se + 0.18f);
        sunDir[0] = ce * 0.85f / sl; sunDir[1] = se / sl; sunDir[2] = -0.42f / sl;
        float me = -se;
        float ml = (float) Math.sqrt(ce * ce * 0.55f + me * me + 0.22f);
        moonDir[0] = -ce * 0.70f / ml; moonDir[1] = Math.max(0.08f, me) / ml; moonDir[2] = -0.47f / ml;

        if (loc.night) {
            dayFactor = 0f;
            nightFactor = 1f;
            horizonGlow = 0f;
        } else {
            dayFactor = smoothstep(-0.08f, 0.20f, se);
            nightFactor = 1f - smoothstep(-0.16f, 0.02f, se);
            horizonGlow = clamp(1f - Math.abs(se) / 0.32f, 0f, 1f);
        }

        // sky colors
        for (int i = 0; i < 3; i++) {
            zenith[i] = ZEN_NIGHT[i] + (ZEN_DAY[i] - ZEN_NIGHT[i]) * dayFactor;
            horizon[i] = HOR_NIGHT[i] + (HOR_DAY[i] - HOR_NIGHT[i]) * dayFactor;
        }
        float glow = horizonGlow * (0.35f + 0.65f * dayFactor);
        for (int i = 0; i < 3; i++) {
            horizon[i] += (HOR_SET[i] - horizon[i]) * glow * 0.78f;
            zenith[i] += (ZEN_SET[i] - zenith[i]) * glow * 0.30f;
        }
        // clouds and rain darken the sky
        float cb = 0.28f + 0.72f * dayFactor;
        for (int i = 0; i < 3; i++) {
            zenith[i] += (OVERCAST[0][i] * cb - zenith[i]) * cloudiness * 0.88f;
            horizon[i] += (OVERCAST[1][i] * cb - horizon[i]) * cloudiness * 0.80f;
        }
        float rk = rainAmt * cb * 0.55f;
        for (int i = 0; i < 3; i++) {
            zenith[i] += (0.26f - zenith[i]) * rk;
            horizon[i] += (0.40f - horizon[i]) * rk;
            fogColor[i] = horizon[i] * 0.96f + 0.02f;
        }
        cloudLight = cb;

        // lighting
        float wSun = smoothstep(0.02f, 0.42f, se);
        float lightDim = 1f - cloudiness * 0.5f - rainAmt * 0.22f;
        if (dayFactor > 0.12f) {
            for (int i = 0; i < 3; i++) {
                lightDir[i] = sunDir[i];
                float warm = SUN_WHITE[i] + (SUN_WARM[i] - SUN_WHITE[i]) * (1f - wSun);
                sunCol[i] = (MOON_COL[i] * (1 - dayFactor) + warm * dayFactor) * Math.max(0.08f, lightDim);
                float ambDay = (i == 0 ? 0.36f : (i == 1 ? 0.40f : 0.46f));
                float ambNight = (i == 0 ? 0.11f : (i == 1 ? 0.14f : 0.24f));
                ambCol[i] = (ambNight + (ambDay - ambNight) * dayFactor) * (1f - cloudiness * 0.22f);
            }
        } else {
            for (int i = 0; i < 3; i++) {
                lightDir[i] = moonDir[i];
                sunCol[i] = MOON_COL[i] * Math.max(0.15f, 1f - cloudiness * 0.4f);
                ambCol[i] = i == 0 ? 0.11f : (i == 1 ? 0.14f : 0.24f);
            }
        }
        float nl = (float) Math.sqrt(lightDir[0] * lightDir[0] + lightDir[1] * lightDir[1] + lightDir[2] * lightDir[2]);
        lightDir[0] /= nl; lightDir[1] /= nl; lightDir[2] /= nl;

        float dayVis = 0.22f + 0.78f * dayFactor;
        waterDeep[0] = loc.waterDeep[0] * dayVis;
        waterDeep[1] = loc.waterDeep[1] * dayVis;
        waterDeep[2] = loc.waterDeep[2] * dayVis;
        waterShallow[0] = loc.waterShallow[0] * dayVis;
        waterShallow[1] = loc.waterShallow[1] * dayVis;
        waterShallow[2] = loc.waterShallow[2] * dayVis;

        float qFar = quality == 0 ? 0.85f : (quality == 1 ? 1f : 1.15f);
        fogStart = 36f * qFar;
        fogDensity = 0.0052f / qFar + cloudiness * 0.0028f + rainAmt * 0.006f;

        // rain particles
        if (rainAmt > 0.05f && !menuMode) {
            int drops = (int) (rainAmt * (quality == 0 ? 3 : 6));
            for (int i = 0; i < drops; i++) {
                float rx = camEye[0] + (rnd.nextFloat() - 0.5f) * 46f;
                float rz = camEye[2] - 8f + (rnd.nextFloat() - 0.5f) * 46f;
                spawnParticle(rx, 11f + rnd.nextFloat() * 5f, rz, 0.4f, -17f - rnd.nextFloat() * 4f, 0f,
                        1.1f, 0.16f, 0.72f, 0.80f, 0.94f, 0.42f, 0.45f);
            }
        }
    }

    private void updateCamera(float dt) {
        if (menuMode) {
            menuCamT += dt * 0.07f;
            float a = menuCamT + 0.6f;
            camEye[0] = (float) Math.cos(a) * 43f;
            camEye[1] = 11.5f + 2.5f * (float) Math.sin(menuCamT * 0.6f);
            camEye[2] = (float) Math.sin(a) * 43f - 3f;
            lookAtTarget(0f, 1.5f, -7f);
            fovDeg = 55f;
        } else {
            // over-the-shoulder third-person camera so the angler does not hide the bobber
            float px = logic.playerX, pz = logic.playerZ;
            float ex = px * 0.72f + 1.05f, ey = 3.15f + (float) Math.sin(time * 1.1f) * 0.015f, ez = pz + 3.2f;
            float ax, ay, az;
            if (logic.phase == GameLogic.PH_FIGHT && logic.target != null) {
                ax = logic.target.x; ay = 0.35f; az = logic.target.z;
            } else if (logic.phase == GameLogic.PH_CAUGHT && logic.target != null) {
                ax = logic.target.x; ay = logic.target.y * 0.6f + 0.5f; az = logic.target.z;
            } else if (logic.phase == GameLogic.PH_CAST) {
                float t = Math.min(1f, logic.castTime / Math.max(0.01f, logic.castDur));
                ax = logic.castFromX + (logic.bobberX - logic.castFromX) * t;
                ay = 0.3f;
                az = logic.castFromZ + (logic.bobberZ - logic.castFromZ) * t;
            } else {
                ax = logic.bobberX; ay = 0.25f; az = logic.bobberZ;
            }
            // blend between straight ahead and the action point
            float k = logic.phase == GameLogic.PH_IDLE || logic.phase == GameLogic.PH_AIM ? 0.35f : 0.55f;
            if (logic.phase == GameLogic.PH_FIGHT || logic.phase == GameLogic.PH_CAUGHT) k = 0.62f;
            float baseZ = pz - 23f;
            camEye[0] = ex; camEye[1] = ey; camEye[2] = ez;
            lookAtTarget(px * 0.55f + ax * k - 0.22f, 0.45f + (ay - 0.45f) * k, baseZ + (az - baseZ) * k);
            fovDeg = logic.phase == GameLogic.PH_FIGHT ? 56f : 58f;
        }
        proj.copyFrom(Mat4.perspective((float) Math.toRadians(fovDeg), aspect, 0.12f, 420f));
        view.copyFrom(Mat4.lookAt(camEye[0], camEye[1], camEye[2],
                camEye[0] + camFwd[0], camEye[1] + camFwd[1], camEye[2] + camFwd[2],
                camUp[0], camUp[1], camUp[2]));
        vp.copyFrom(proj).mul(view);
    }

    private void lookAtTarget(float tx, float ty, float tz) {
        float fx = tx - camEye[0], fy = ty - camEye[1], fz = tz - camEye[2];
        float fl = (float) Math.sqrt(fx * fx + fy * fy + fz * fz);
        fx /= fl; fy /= fl; fz /= fl;
        camFwd[0] = fx; camFwd[1] = fy; camFwd[2] = fz;
        // right = cross(fwd, worldUp(0,1,0))
        float rx = -fz, ry = 0f, rz = fx;
        float rl = (float) Math.sqrt(rx * rx + rz * rz);
        if (rl < 1e-4f) { rx = 1; rz = 0; rl = 1; }
        rx /= rl; rz /= rl;
        camRight[0] = rx; camRight[1] = ry; camRight[2] = rz;
        // up = cross(right, fwd)
        camUp[0] = camRight[1] * camFwd[2] - camRight[2] * camFwd[1];
        camUp[1] = camRight[2] * camFwd[0] - camRight[0] * camFwd[2];
        camUp[2] = camRight[0] * camFwd[1] - camRight[1] * camFwd[0];
    }

    private void updateRodTip() {
        if (menuMode) {
            logic.rodTipX = 0f; logic.rodTipY = 2.6f; logic.rodTipZ = 10f;
            return;
        }
        float[] b = rodBase();
        float[] tip = rodTip(b);
        logic.rodTipX = tip[0]; logic.rodTipY = tip[1]; logic.rodTipZ = tip[2];
    }

    private float[] rodBase() {
        // right hand of the angler, rotated with the player heading
        float yaw = logic.playerYaw;
        float c = (float) Math.cos(yaw), s = (float) Math.sin(yaw);
        float lx = 0.32f, lz = -0.27f;
        float wx = lx * c - lz * s;
        float wz = lx * s + lz * c;
        float bob = Math.abs((float) Math.sin(logic.walkPhase)) * 0.045f * logic.walkAmt;
        return new float[]{
                logic.playerX + wx,
                GameLogic.DOCK_TOP_Y + 1.28f + bob,
                logic.playerZ + wz
        };
    }

    private float[] rodDir() {
        float yaw = 0f;
        float pitch = 0.72f;
        if (logic.phase == GameLogic.PH_AIM) {
            yaw = logic.aimYaw * 0.7f;
            pitch = 0.72f + logic.aimPower * 0.28f;
        } else if (logic.phase == GameLogic.PH_CAST) {
            // fast forward swish while the bobber flies
            float t = clamp(logic.castTime / Math.max(0.01f, logic.castDur), 0f, 1f);
            yaw = logic.aimYaw * 0.5f;
            pitch = 0.42f + (float) Math.sin(Math.PI * Math.min(1f, t * 1.25f)) * 0.95f;
        } else if (logic.phase == GameLogic.PH_CAUGHT) {
            pitch = 0.92f;
        } else if (logic.phase == GameLogic.PH_FIGHT) {
            pitch = 0.62f;
        }
        float dx = camFwd[0] + camRight[0] * yaw + camUp[0] * pitch;
        float dy = camFwd[1] + camRight[1] * yaw + camUp[1] * pitch;
        float dz = camFwd[2] + camRight[2] * yaw + camUp[2] * pitch;
        float l = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        return new float[]{dx / l, dy / l, dz / l};
    }

    private float[] rodTip(float[] base) {
        float len = 3.1f;
        float[] dir = rodDir();
        float bend = logic.rodBend;
        if (logic.phase == GameLogic.PH_CAST) bend = Math.max(bend, 0.25f + 0.2f * logic.aimPower);
        float tx = base[0] + dir[0] * len, ty = base[1] + dir[1] * len, tz = base[2] + dir[2] * len;
        if (bend > 0.001f) {
            float fx, fy, fz;
            if (logic.phase == GameLogic.PH_FIGHT && logic.target != null) {
                fx = logic.target.x - base[0]; fy = -0.3f - base[1]; fz = logic.target.z - base[2];
            } else {
                fx = logic.bobberX - base[0]; fy = -base[1]; fz = logic.bobberZ - base[2];
            }
            float fl = (float) Math.sqrt(fx * fx + fy * fy + fz * fz) + 1e-4f;
            fx /= fl; fy /= fl; fz /= fl;
            float k = bend * 0.42f * len;
            tx += (fx - dir[0]) * k - camUp[0] * bend * 0.38f;
            ty += (fy - dir[1]) * k - camUp[1] * bend * 0.38f;
            tz += (fz - dir[2]) * k - camUp[2] * bend * 0.38f;
        }
        return new float[]{tx, ty, tz};
    }

    // ---------------------------------------------------------------- particles

    private void spawnParticle(float x, float y, float z, float vx, float vy, float vz, float life,
                               float size, float r, float g, float b, float a, float grav) {
        int i = particleCursor;
        particleCursor = (particleCursor + 1) % MAX_PARTICLES;
        if (particleCount < MAX_PARTICLES) particleCount++;
        px[i] = x; py[i] = y; pz[i] = z;
        pvx[i] = vx; pvy[i] = vy; pvz[i] = vz;
        plife[i] = life; pmax[i] = life;
        psz[i] = size;
        pcr[i] = r; pcg[i] = g; pcb[i] = b;
        // gravity stored in plife high bits? keep separate array below
        pGrav[i] = grav;
        pa[i] = a;
    }

    private final float[] pGrav = new float[MAX_PARTICLES];
    private final float[] pa = new float[MAX_PARTICLES];

    private void spawnSplash(float x, float z, int count, float power) {
        int lim = quality == 0 ? count / 2 : count;
        for (int i = 0; i < lim; i++) {
            double a = rnd.nextDouble() * Math.PI * 2;
            float sp = (0.6f + rnd.nextFloat() * 1.6f) * power;
            spawnParticle(x + (float) Math.cos(a) * 0.12f, 0.08f, z + (float) Math.sin(a) * 0.12f,
                    (float) Math.cos(a) * sp * 0.55f, 1.6f * power + rnd.nextFloat() * 2.2f * power, (float) Math.sin(a) * sp * 0.55f,
                    0.55f + rnd.nextFloat() * 0.45f, 0.6f + rnd.nextFloat() * 0.7f,
                    0.82f, 0.92f, 1.0f, 0.9f, 9.8f);
        }
    }

    private void updateParticles(float dt) {
        for (int i = 0; i < MAX_PARTICLES; i++) {
            if (plife[i] <= 0f) continue;
            plife[i] -= dt;
            pvy[i] -= pGrav[i] * dt;
            px[i] += pvx[i] * dt; py[i] += pvy[i] * dt; pz[i] += pvz[i] * dt;
            if (pGrav[i] > 1f && py[i] < 0.0f) plife[i] = 0f;
            if (pGrav[i] < 1f && py[i] < 0f) plife[i] = 0f;
        }
    }

    // ---------------------------------------------------------------- logic events

    private void onLogicEvent(int type, Object data) {
        switch (type) {
            case GameLogic.EVT_CAST:
                if (sound != null) sound.play(SoundEngine.SFX_CAST);
                break;
            case GameLogic.EVT_LAND:
                spawnSplash(logic.bobberX, logic.bobberZ, 16, 1.0f);
                if (sound != null) sound.play(SoundEngine.SFX_SPLASH);
                break;
            case GameLogic.EVT_NIBBLE:
                spawnSplash(logic.bobberX, logic.bobberZ, 3, 0.4f);
                if (sound != null) sound.play(SoundEngine.SFX_NIBBLE);
                break;
            case GameLogic.EVT_BITE:
                spawnSplash(logic.bobberX, logic.bobberZ, 12, 0.9f);
                if (sound != null) sound.play(SoundEngine.SFX_BITE);
                break;
            case GameLogic.EVT_HOOK:
                spawnSplash(logic.bobberX, logic.bobberZ, 14, 1.2f);
                if (sound != null) sound.play(SoundEngine.SFX_HOOK);
                break;
            case GameLogic.EVT_DASH:
                if (logic.target != null) spawnSplash(logic.target.x, logic.target.z, 10, 1.1f);
                if (sound != null) sound.play(SoundEngine.SFX_DASH);
                break;
            case GameLogic.EVT_CATCH:
                if (logic.target != null) spawnSplash(logic.target.jumpX, logic.target.jumpZ, 26, 1.6f);
                if (sound != null) sound.play(SoundEngine.SFX_CATCH);
                break;
            case GameLogic.EVT_RETRIEVE:
                spawnSplash(logic.bobberX, logic.bobberZ, 4, 0.35f);
                if (sound != null) sound.play(SoundEngine.SFX_REEL);
                break;
            case GameLogic.EVT_LOST:
                String reason = String.valueOf(data);
                if (sound != null) sound.play(reason.startsWith("The line") ? SoundEngine.SFX_BREAK : SoundEngine.SFX_LOST);
                break;
            default:
                break;
        }
        if (listener != null) listener.onGameEvent(type, data);
    }

    // ---------------------------------------------------------------- drawing

    private void setMainCommon(int p, int uCam, int uLight, int uSun, int uAmb, int uEmit,
                               int uFogC, int uFogS, int uFogD) {
        GLES20.glUniform3f(uCam, camEye[0], camEye[1], camEye[2]);
        GLES20.glUniform3f(uLight, lightDir[0], lightDir[1], lightDir[2]);
        GLES20.glUniform3f(uSun, sunCol[0], sunCol[1], sunCol[2]);
        GLES20.glUniform3f(uAmb, ambCol[0], ambCol[1], ambCol[2]);
        GLES20.glUniform1f(uEmit, 0f);
        GLES20.glUniform3f(uFogC, fogColor[0], fogColor[1], fogColor[2]);
        GLES20.glUniform1f(uFogS, fogStart);
        GLES20.glUniform1f(uFogD, fogDensity);
    }

    private void drawMesh(int p, int uMVP, int uModel, int uColorMul, int uEmit, Mesh mesh, Mat4 model, float r, float g, float b, float emit) {
        tmpMVP.copyFrom(vp).mul(model);
        GLES20.glUniformMatrix4fv(uMVP, 1, false, tmpMVP.m, 0);
        GLES20.glUniformMatrix4fv(uModel, 1, false, model.m, 0);
        GLES20.glUniform3f(uColorMul, r, g, b);
        GLES20.glUniform1f(uEmit, emit);
        mesh.draw(0, 1, 2);
    }

    private static float clamp(float v, float lo, float hi) { return v < lo ? lo : (v > hi ? hi : v); }

    private static float smoothstep(float a, float b, float x) {
        float t = clamp((x - a) / (b - a), 0f, 1f);
        return t * t * (3f - 2f * t);
    }

    private void drawFrame() {
        GLES20.glClearColor(fogColor[0], fogColor[1], fogColor[2], 1f);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);

        drawSky();

        GLES20.glEnable(GLES20.GL_DEPTH_TEST);
        GLES20.glDepthMask(true);
        GLES20.glDisable(GLES20.GL_BLEND);

        // opaque world
        GLES20.glUseProgram(pMain);
        setMainCommon(pMain, mCamPos, mLightDir, mSunColor, mAmbient, mEmit, mFogColor, mFogStart, mFogDensity);
        tmpModel.identity();
        tmpMVP.copyFrom(vp).mul(tmpModel);
        GLES20.glUniformMatrix4fv(mMVP, 1, false, tmpMVP.m, 0);
        GLES20.glUniformMatrix4fv(mModel, 1, false, tmpModel.m, 0);
        GLES20.glUniform3f(mColorMul, 1f, 1f, 1f);
        GLES20.glUniform1f(mEmit, 0f);
        GLES20.glEnableVertexAttribArray(0);
        GLES20.glEnableVertexAttribArray(1);
        GLES20.glEnableVertexAttribArray(2);
        terrainMesh.draw(0, 1, 2);
        vegMesh.draw(0, 1, 2);
        dockMesh.draw(0, 1, 2);
        // lantern for night locations
        boolean night = Definitions.LOCATIONS[curLoc].night;
        float lanternEmit = night ? 0.9f : (0.25f + 0.5f * (1f - dayFactor));
        Mat4 pole = Mat4.multiply(Mat4.translation(1.28f, 1.75f, 6.3f), Mat4.scale(0.09f, 2.2f, 0.09f));
        drawMesh(pMain, mMVP, mModel, mColorMul, mEmit, box, pole, 0.25f, 0.2f, 0.15f, 0f);
        Mat4 lamp = Mat4.multiply(Mat4.translation(1.28f, 2.95f, 6.3f), Mat4.scale(0.26f, 0.34f, 0.26f));
        drawMesh(pMain, mMVP, mModel, mColorMul, mEmit, box, lamp, 1.0f, 0.82f, 0.45f, lanternEmit);

        // angler, rod and bobber
        if (!menuMode) drawPlayer(pMain);
        drawBobber(pMain);
        if (!menuMode) drawRod(pMain);

        // fish
        if (!logic.fish.isEmpty()) {
            GLES20.glUseProgram(pFish);
            setMainCommon(pFish, fCamPos, fLightDir, fSunColor, fAmbient, fEmit, fFogColor, fFogStart, fFogDensity);
            for (int i = 0; i < logic.fish.size(); i++) {
                GameLogic.Fish f = logic.fish.get(i);
                if (quality == 0 && f != logic.target && (i & 1) == 1) continue;
                drawFish(f);
            }
        }

        drawWater();
        drawParticles();

        // fishing line
        if (!menuMode && logic.phase != GameLogic.PH_IDLE) drawLine();
    }

    private void drawSky() {
        GLES20.glDisable(GLES20.GL_DEPTH_TEST);
        GLES20.glDepthMask(false);
        GLES20.glUseProgram(pSky);
        GLES20.glUniform3f(sForward, camFwd[0], camFwd[1], camFwd[2]);
        GLES20.glUniform3f(sRight, camRight[0], camRight[1], camRight[2]);
        GLES20.glUniform3f(sUp, camUp[0], camUp[1], camUp[2]);
        GLES20.glUniform1f(sTanHalfFov, (float) Math.tan(Math.toRadians(fovDeg) * 0.5f));
        GLES20.glUniform1f(sAspect, aspect);
        GLES20.glUniform1f(sTime, time);
        GLES20.glUniform1f(sNight, nightFactor * (1f - cloudiness * 0.7f));
        GLES20.glUniform1f(sCloud, cloudiness);
        GLES20.glUniform3f(sZenith, zenith[0], zenith[1], zenith[2]);
        GLES20.glUniform3f(sHorizon, horizon[0], horizon[1], horizon[2]);
        float se = Definitions.LOCATIONS[curLoc].night ? 0f : Math.max(0f, sunDir[1]);
        float sd = Definitions.LOCATIONS[curLoc].night ? 1f : (1f - cloudiness * 0.85f);
        GLES20.glUniform3f(sSunDir, sunDir[0], sunDir[1], sunDir[2]);
        GLES20.glUniform3f(sSunColor, sunCol[0] * sd * (0.4f + 0.6f * (1f - nightFactor)), sunCol[1] * sd, sunCol[2] * sd);
        GLES20.glUniform3f(sMoonDir, moonDir[0], moonDir[1], moonDir[2]);
        GLES20.glUniform3f(sCloudColor, (0.55f + 0.42f * cloudLight), (0.57f + 0.42f * cloudLight), (0.62f + 0.40f * cloudLight));
        skyBuffer.position(0);
        GLES20.glVertexAttribPointer(0, 2, GLES20.GL_FLOAT, false, 0, skyBuffer);
        GLES20.glEnableVertexAttribArray(0);
        GLES20.glDisableVertexAttribArray(1);
        GLES20.glDisableVertexAttribArray(2);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
        GLES20.glDepthMask(true);
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);
    }

    private float bobberRenderY() {
        if (logic.phase == GameLogic.PH_CAST) {
            float t = clamp(logic.castTime / logic.castDur, 0f, 1f);
            return logic.castFromY + (0.05f - logic.castFromY) * t + logic.castArc * (float) Math.sin(Math.PI * t);
        }
        float w = GameLogic.waveY(logic.bobberX, logic.bobberZ, time);
        float bob = 0.03f * (float) Math.sin(time * 2.3f);
        return w + 0.04f - logic.bobberDip + bob;
    }

    private float bobberRenderX() {
        if (logic.phase == GameLogic.PH_CAST) {
            float t = clamp(logic.castTime / logic.castDur, 0f, 1f);
            return logic.castFromX + (logic.bobberX - logic.castFromX) * t;
        }
        return logic.bobberX;
    }

    private float bobberRenderZ() {
        if (logic.phase == GameLogic.PH_CAST) {
            float t = clamp(logic.castTime / logic.castDur, 0f, 1f);
            return logic.castFromZ + (logic.bobberZ - logic.castFromZ) * t;
        }
        return logic.bobberZ;
    }

    private void drawBobber(int p) {
        if (menuMode) return;
        if (logic.phase == GameLogic.PH_IDLE || logic.phase == GameLogic.PH_OVER) return;
        if (logic.phase == GameLogic.PH_FIGHT || logic.phase == GameLogic.PH_CAUGHT || logic.phase == GameLogic.PH_LOST) return;
        float bx = bobberRenderX(), by = bobberRenderY(), bz = bobberRenderZ();
        tmpModel.copyFrom(Mat4.multiply(Mat4.translation(bx, by, bz), Mat4.scale(0.30f, 0.30f, 0.30f)));
        drawMesh(p, mMVP, mModel, mColorMul, mEmit, sphere, tmpModel, 0.95f, 0.18f, 0.12f, 0.12f);
        tmpModel.copyFrom(Mat4.multiply(Mat4.translation(bx, by + 0.10f, bz), Mat4.scale(0.16f, 0.16f, 0.16f)));
        drawMesh(p, mMVP, mModel, mColorMul, mEmit, sphere, tmpModel, 1f, 1f, 1f, 0.08f);
    }

    private void drawRod(int p) {
        if (logic.phase == GameLogic.PH_OVER) return;
        float[] base = rodBase();
        float[] dir = rodDir();
        float tip[] = rodTip(base);
        float len = 3.1f;
        // quadratic bezier: base -> control -> tip
        float cx = base[0] + dir[0] * len * 0.5f, cy = base[1] + dir[1] * len * 0.5f, cz = base[2] + dir[2] * len * 0.5f;
        float[] rodCol = Definitions.RODS[state.eqRod].color;
        int segs = 8;
        float prevX = base[0], prevY = base[1], prevZ = base[2];
        for (int i = 1; i <= segs; i++) {
            float t = i / (float) segs;
            float u = 1f - t;
            float x = u * u * base[0] + 2 * u * t * cx + t * t * tip[0];
            float y = u * u * base[1] + 2 * u * t * cy + t * t * tip[1];
            float z = u * u * base[2] + 2 * u * t * cz + t * t * tip[2];
            float rad = 0.034f - 0.018f * t;
            drawSegment(p, prevX, prevY, prevZ, x, y, z, rad, rodCol[0], rodCol[1], rodCol[2], 0.05f);
            prevX = x; prevY = y; prevZ = z;
        }
        // reel near the base
        float rx = base[0] + dir[0] * 0.45f - camUp[0] * 0.14f;
        float ry = base[1] + dir[1] * 0.45f - camUp[1] * 0.14f;
        float rz = base[2] + dir[2] * 0.45f - camUp[2] * 0.14f;
        tmpModel.copyFrom(Mat4.multiply(Mat4.translation(rx, ry, rz), Mat4.scale(0.13f, 0.13f, 0.16f)));
        drawMesh(p, mMVP, mModel, mColorMul, mEmit, box, tmpModel, 0.22f, 0.24f, 0.28f, 0.05f);
    }

    private void drawSegment(int p, float x1, float y1, float z1, float x2, float y2, float z2,
                             float rad, float r, float g, float b, float emit) {
        float dx = x2 - x1, dy = y2 - y1, dz = z2 - z1;
        float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1e-5f) return;
        Mat4 rot = Mat4.alignYTo(dx, dy, dz);
        Mat4 tr = Mat4.translation((x1 + x2) * 0.5f, (y1 + y2) * 0.5f, (z1 + z2) * 0.5f);
        Mat4 sc = Mat4.scale(rad * 2f, len, rad * 2f);
        tmpModel.copyFrom(tr).mul(rot).mul(sc);
        drawMesh(p, mMVP, mModel, mColorMul, mEmit, cyl, tmpModel, r, g, b, emit);
    }

    private void drawLimb(int p, Mat4 yawT, float hipX, float hipY, float hipZ, float swing,
                          float downY, float sx, float sy, float sz, float r, float g, float b) {
        Mat4 m = Mat4.multiply(yawT, Mat4.translation(hipX, hipY, hipZ));
        m.mul(Mat4.rotX(swing));
        m.mul(Mat4.translation(0f, downY, 0f));
        m.mul(Mat4.scale(sx, sy, sz));
        drawMesh(p, mMVP, mModel, mColorMul, mEmit, box, m, r, g, b, 0.04f);
    }

    private void drawPlayer(int p) {
        if (menuMode || logic.phase == GameLogic.PH_OVER) return;
        float yaw = logic.playerYaw;
        float walk = logic.walkAmt;
        float ph = logic.walkPhase;
        float swing = (float) Math.sin(ph) * 0.62f * walk;
        float bob = Math.abs((float) Math.sin(ph)) * 0.045f * walk;
        Mat4 ry = Mat4.multiply(Mat4.translation(logic.playerX, GameLogic.DOCK_TOP_Y, logic.playerZ), Mat4.rotY(-yaw));
        float[] jacket = {0.15f, 0.40f, 0.62f};
        float[] vest = {0.90f, 0.42f, 0.14f};
        float[] pants = {0.13f, 0.19f, 0.29f};
        float[] skin = {0.86f, 0.66f, 0.50f};
        float[] hat = {0.64f, 0.51f, 0.30f};
        // legs
        drawLimb(p, ry, -0.15f, 0.86f + bob, 0f, swing, -0.43f, 0.21f, 0.86f, 0.24f, pants[0], pants[1], pants[2]);
        drawLimb(p, ry, 0.15f, 0.86f + bob, 0f, -swing, -0.43f, 0.21f, 0.86f, 0.24f, pants[0], pants[1], pants[2]);
        // torso and vest
        Mat4 torso = Mat4.multiply(ry, Mat4.translation(0f, 1.17f + bob, 0f));
        torso.mul(Mat4.scale(0.50f, 0.62f, 0.30f));
        drawMesh(p, mMVP, mModel, mColorMul, mEmit, box, torso, jacket[0], jacket[1], jacket[2], 0.04f);
        Mat4 vestM = Mat4.multiply(ry, Mat4.translation(0f, 1.18f + bob, 0f));
        vestM.mul(Mat4.scale(0.54f, 0.42f, 0.34f));
        drawMesh(p, mMVP, mModel, mColorMul, mEmit, box, vestM, vest[0], vest[1], vest[2], 0.04f);
        // head
        Mat4 head = Mat4.multiply(ry, Mat4.translation(0f, 1.62f + bob, 0f));
        head.mul(Mat4.scale(0.34f, 0.38f, 0.34f));
        drawMesh(p, mMVP, mModel, mColorMul, mEmit, sphere, head, skin[0], skin[1], skin[2], 0.04f);
        // hat
        Mat4 brim = Mat4.multiply(ry, Mat4.translation(0f, 1.81f + bob, 0f));
        brim.mul(Mat4.scale(0.56f, 0.06f, 0.56f));
        drawMesh(p, mMVP, mModel, mColorMul, mEmit, cyl, brim, hat[0], hat[1], hat[2], 0.04f);
        Mat4 crown = Mat4.multiply(ry, Mat4.translation(0f, 1.92f + bob, 0f));
        crown.mul(Mat4.scale(0.30f, 0.18f, 0.30f));
        drawMesh(p, mMVP, mModel, mColorMul, mEmit, cyl, crown, hat[0], hat[1], hat[2], 0.04f);
        // nose (shows the facing direction)
        Mat4 nose = Mat4.multiply(ry, Mat4.translation(0f, 1.60f + bob, -0.19f));
        nose.mul(Mat4.scale(0.08f, 0.08f, 0.11f));
        drawMesh(p, mMVP, mModel, mColorMul, mEmit, box, nose, skin[0] * 0.92f, skin[1] * 0.88f, skin[2] * 0.88f, 0.04f);
        // arms
        drawLimb(p, ry, -0.32f, 1.43f + bob, 0f, -swing * 0.85f, -0.32f, 0.16f, 0.64f, 0.18f, jacket[0], jacket[1], jacket[2]);
        // right arm reaches forward to hold the rod
        Mat4 rightArm = Mat4.multiply(ry, Mat4.translation(0.32f, 1.43f + bob, 0f));
        rightArm.mul(Mat4.rotX(1.12f));
        rightArm.mul(Mat4.translation(0f, -0.30f, 0f));
        rightArm.mul(Mat4.scale(0.16f, 0.60f, 0.18f));
        drawMesh(p, mMVP, mModel, mColorMul, mEmit, box, rightArm, jacket[0], jacket[1], jacket[2], 0.04f);
    }

    private void drawFish(GameLogic.Fish f) {
        Definitions.FishSpecies sp = Definitions.FISH[f.species];
        float yaw = f.yaw;
        float pitch = f.pitch;
        float y = f.y;
        if (f.jumpT >= 0f && f == logic.target && logic.phase == GameLogic.PH_CAUGHT) {
            yaw = 0.35f + (float) Math.sin(f.spin) * 0.9f;
            pitch = (float) Math.sin(f.spin * 1.7f) * 0.5f;
        }
        tmpA.copyFrom(Mat4.translation(f.x, y, f.z));
        tmpB.copyFrom(Mat4.rotY(yaw)).mul(Mat4.rotZ(pitch)).mul(Mat4.scale(f.size, f.size, f.size));
        tmpModel.copyFrom(tmpA).mul(tmpB);
        tmpMVP.copyFrom(vp).mul(tmpModel);
        GLES20.glUniformMatrix4fv(fMVP, 1, false, tmpMVP.m, 0);
        GLES20.glUniformMatrix4fv(fModel, 1, false, tmpModel.m, 0);
        GLES20.glUniform3f(fColorMul, 1f, 1f, 1f);
        float wig = 0.07f + Math.min(0.10f, f.size * 0.035f);
        if (f.state == GameLogic.FS_FLEE) wig *= 1.6f;
        if (f == logic.target && logic.phase == GameLogic.PH_FIGHT) wig *= 1.7f;
        if (f == logic.target && logic.phase == GameLogic.PH_CAUGHT) wig *= 2.2f;
        GLES20.glUniform1f(fPhase, f.phase);
        GLES20.glUniform1f(fWiggle, wig);
        // surface fish under bright sky get a slight glow so they read through the water
        GLES20.glUniform1f(fEmit, 0.10f + 0.06f * dayFactor);
        fishMeshes[f.species].draw(0, 1, 2);
    }

    private void drawWater() {
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA);
        GLES20.glDepthMask(false);
        GLES20.glUseProgram(pWater);
        tmpMVP.copyFrom(vp);
        GLES20.glUniformMatrix4fv(wMVP, 1, false, tmpMVP.m, 0);
        GLES20.glUniform3f(wCamPos, camEye[0], camEye[1], camEye[2]);
        GLES20.glUniform1f(wTime, time);
        GLES20.glUniform3f(wSunDir, lightDir[0], lightDir[1], lightDir[2]);
        GLES20.glUniform3f(wSunColor, sunCol[0], sunCol[1], sunCol[2]);
        GLES20.glUniform3f(wAmbient, ambCol[0], ambCol[1], ambCol[2]);
        GLES20.glUniform3f(wHorizon, horizon[0], horizon[1], horizon[2]);
        GLES20.glUniform3f(wWaterDeep, waterDeep[0], waterDeep[1], waterDeep[2]);
        GLES20.glUniform3f(wWaterShallow, waterShallow[0], waterShallow[1], waterShallow[2]);
        GLES20.glUniform3f(wFogColor, fogColor[0], fogColor[1], fogColor[2]);
        GLES20.glUniform1f(wFogStart, fogStart);
        GLES20.glUniform1f(wFogDensity, fogDensity);
        GLES20.glUniform1f(wRain, rainAmt);
        float rpx, rpz, ramp;
        if ((logic.phase == GameLogic.PH_FIGHT || logic.phase == GameLogic.PH_CAUGHT) && logic.target != null) {
            rpx = logic.target.x; rpz = logic.target.z; ramp = 1.9f;
        } else if (menuMode && !logic.fish.isEmpty()) {
            // menu ambience: ripples follow a swimming fish instead of sitting still
            GameLogic.Fish f = logic.fish.get(0);
            rpx = f.x; rpz = f.z; ramp = 0.7f;
        } else {
            rpx = logic.bobberX; rpz = logic.bobberZ;
            ramp = logic.phase == GameLogic.PH_BITE ? 1.7f : 1.0f;
        }
        GLES20.glUniform2f(wRipplePos, rpx, rpz);
        GLES20.glUniform1f(wRippleAmt, ramp * (0.55f + 0.45f * dayFactor));
        GLES20.glEnableVertexAttribArray(0);
        GLES20.glDisableVertexAttribArray(1);
        GLES20.glDisableVertexAttribArray(2);
        waterMesh.draw(0, 1, 2);
        GLES20.glDepthMask(true);
        GLES20.glDisable(GLES20.GL_BLEND);
    }

    private void drawParticles() {
        int count = 0;
        pointBuffer.position(0);
        for (int i = 0; i < MAX_PARTICLES && count < MAX_PARTICLES; i++) {
            if (plife[i] <= 0f) continue;
            float a = pa[i] * Math.min(1f, plife[i] / (pmax[i] * 0.4f));
            pointBuffer.put(px[i]).put(py[i]).put(pz[i]).put(pcr[i]).put(pcg[i]).put(pcb[i]).put(a).put(psz[i]);
            count++;
        }
        if (count == 0) return;
        pointBuffer.position(0);
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA);
        GLES20.glDepthMask(false);
        GLES20.glUseProgram(pPoint);
        GLES20.glUniformMatrix4fv(ptMVP, 1, false, vp.m, 0);
        GLES20.glUniform1f(ptSize, 16f * pointScale);
        GLES20.glEnableVertexAttribArray(0);
        GLES20.glVertexAttribPointer(0, 3, GLES20.GL_FLOAT, false, 8 * 4, pointBuffer);
        // aColor and aSize are bound to locations 2 and 3 in program()
        GLES20.glEnableVertexAttribArray(2);
        pointBuffer.position(3);
        GLES20.glVertexAttribPointer(2, 4, GLES20.GL_FLOAT, false, 8 * 4, pointBuffer);
        GLES20.glEnableVertexAttribArray(3);
        pointBuffer.position(7);
        GLES20.glVertexAttribPointer(3, 1, GLES20.GL_FLOAT, false, 8 * 4, pointBuffer);
        pointBuffer.position(0);
        GLES20.glDrawArrays(GLES20.GL_POINTS, 0, count);
        GLES20.glDisableVertexAttribArray(2);
        GLES20.glDisableVertexAttribArray(3);
        GLES20.glDepthMask(true);
        GLES20.glDisable(GLES20.GL_BLEND);
    }

    private void drawLine() {
        float[] base = rodBase();
        float[] tip = rodTip(base);
        float ex, ey, ez;
        boolean toFish = logic.target != null && (logic.phase == GameLogic.PH_FIGHT || logic.phase == GameLogic.PH_CAUGHT);
        float sag;
        if (toFish) {
            ex = logic.target.x; ey = Math.max(0.05f, logic.target.y); ez = logic.target.z;
            sag = (1f - clamp(logic.tension / 100f, 0f, 1f)) * 1.6f + 0.1f;
        } else {
            ex = bobberRenderX(); ey = bobberRenderY() + 0.08f; ez = bobberRenderZ();
            sag = logic.phase == GameLogic.PH_CAST ? 0.35f : 0.9f;
        }
        int n = 14;
        for (int i = 0; i <= n; i++) {
            float t = i / (float) n;
            float u = 1f - t;
            linePts[i * 3] = u * tip[0] + t * ex;
            linePts[i * 3 + 1] = u * tip[1] + t * ey - sag * 4f * t * u;
            linePts[i * 3 + 2] = u * tip[2] + t * ez;
        }
        lineBuffer.position(0);
        lineBuffer.put(linePts, 0, (n + 1) * 3);
        lineBuffer.position(0);
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA);
        GLES20.glLineWidth(2f);
        GLES20.glUseProgram(pLine);
        GLES20.glUniformMatrix4fv(lnMVP, 1, false, vp.m, 0);
        float tint = 0.7f + 0.3f * dayFactor;
        GLES20.glUniform4f(lnColor, 0.92f * tint, 0.94f * tint, 0.98f * tint, 0.85f);
        GLES20.glEnableVertexAttribArray(0);
        GLES20.glDisableVertexAttribArray(1);
        GLES20.glDisableVertexAttribArray(2);
        GLES20.glVertexAttribPointer(0, 3, GLES20.GL_FLOAT, false, 0, lineBuffer);
        GLES20.glDrawArrays(GLES20.GL_LINE_STRIP, 0, n + 1);
        GLES20.glDisable(GLES20.GL_BLEND);
    }
}
