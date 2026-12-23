package ir.aminmdp.mygame;

import android.content.Context;
import android.opengl.GLSurfaceView;
import android.view.MotionEvent;

import ir.aminmdp.mygame.game.SceneRenderer;

/** GL surface that forwards single-finger gestures to the fishing simulation. */
public class GameView extends GLSurfaceView {

    private SceneRenderer renderer;
    private float lastX, lastY;
    private boolean tracking = false;
    private final float density;

    public GameView(Context ctx) {
        super(ctx);
        density = ctx.getResources().getDisplayMetrics().density;
        setEGLContextClientVersion(2);
        setEGLConfigChooser(8, 8, 8, 8, 16, 0);
        setPreserveEGLContextOnPause(true);
        setFocusable(true);
        setFocusableInTouchMode(true);
    }

    public void setRenderer(SceneRenderer r) {
        renderer = r;
        super.setRenderer(r);
        setRenderMode(GLSurfaceView.RENDERMODE_CONTINUOUSLY);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (renderer != null) renderer.setPointScale(density);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (renderer == null) return true;
        int action = e.getActionMasked();
        float x = e.getX(), y = e.getY();
        switch (action) {
            case MotionEvent.ACTION_DOWN:
                tracking = true;
                lastX = x; lastY = y;
                queueEvent(() -> renderer.getLogic().onTouchDown(x, y));
                break;
            case MotionEvent.ACTION_MOVE:
                if (tracking) {
                    float lx = x, ly = y;
                    int w = getWidth(), h = getHeight();
                    queueEvent(() -> renderer.getLogic().onTouchMove(lx, ly, w, h));
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (tracking) {
                    tracking = false;
                    queueEvent(() -> renderer.getLogic().onTouchUp());
                }
                break;
            default:
                break;
        }
        return true;
    }
}
