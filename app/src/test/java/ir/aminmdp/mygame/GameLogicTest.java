package ir.aminmdp.mygame;

import org.junit.Test;

import ir.aminmdp.mygame.game.GameLogic;
import ir.aminmdp.mygame.game.GameState;
import ir.aminmdp.mygame.game.Definitions;

import static org.junit.Assert.assertTrue;

public class GameLogicTest {

    @Test
    public void stateMachineAndMovement() {
        GameState state = new GameState();
        GameLogic logic = new GameLogic((type, data) -> {});
        logic.rnd.setSeed(42L);
        logic.startSession(Definitions.MODE_FREE, 0, -1, state);
        assertTrue(logic.phase == GameLogic.PH_IDLE);

        // movement stays inside the dock
        logic.setMoveInput(1f, 0f);
        for (int i = 0; i < 120; i++) logic.update(1f / 60f, state);
        assertTrue(logic.playerX > 0f && logic.playerX <= GameLogic.DOCK_MAX_X);
        logic.setMoveInput(0f, -1f);
        for (int i = 0; i < 120; i++) logic.update(1f / 60f, state);
        assertTrue(logic.playerZ < 15.6f && logic.playerZ >= GameLogic.DOCK_MIN_Z);
        logic.setMoveInput(0f, 0f);
        for (int i = 0; i < 60; i++) logic.update(1f / 60f, state);

        // cast
        logic.onTouchDown(100f, 500f);
        logic.onTouchMove(100f, 200f, 1000f, 2000f);
        logic.onTouchUp();
        assertTrue(logic.phase == GameLogic.PH_CAST);

        // duplicate cast attempts are ignored
        logic.onTouchDown(50f, 50f);
        logic.onTouchUp();
        assertTrue(logic.phase == GameLogic.PH_CAST);

        // wait for the bobber to land
        for (int i = 0; i < 300 && logic.phase == GameLogic.PH_CAST; i++) logic.update(1f / 60f, state);
        assertTrue("phase=" + logic.phase + " castTime=" + logic.castTime + " castDur=" + logic.castDur, logic.phase == GameLogic.PH_WAIT);
        assertTrue(logic.target != null);

        // retrieve the line
        logic.onTouchDown(0f, 0f);
        assertTrue(logic.phase == GameLogic.PH_IDLE);
        assertTrue(logic.target == null);

        // cast again and try to reach a bite
        logic.setMoveInput(0f, 0f);
        logic.onTouchDown(100f, 500f);
        logic.onTouchMove(100f, 200f, 1000f, 2000f);
        logic.onTouchUp();
        for (int i = 0; i < 300 && logic.phase == GameLogic.PH_CAST; i++) logic.update(1f / 60f, state);
        for (int i = 0; i < 2400 && logic.phase == GameLogic.PH_WAIT; i++) logic.update(1f / 60f, state);
        if (logic.phase == GameLogic.PH_BITE) {
            logic.onTouchDown(0f, 0f);
            assertTrue(logic.phase == GameLogic.PH_FIGHT);
            int moneyBefore = state.money;
            for (int i = 0; i < 7200 && logic.phase == GameLogic.PH_FIGHT; i++) {
                boolean hold = !logic.dashActive && logic.tension < 82f;
                if (logic.tension < 12f) hold = true;
                logic.setReelHeld(hold);
                logic.update(1f / 60f, state);
            }
            assertTrue("phase=" + logic.phase + " dist=" + logic.fishDist + " tension=" + logic.tension,
                    logic.phase == GameLogic.PH_CAUGHT || logic.phase == GameLogic.PH_LOST || logic.phase == GameLogic.PH_IDLE);
            if (logic.phase == GameLogic.PH_CAUGHT) {
                assertTrue(logic.lastCatch != null);
                assertTrue(state.money >= moneyBefore);
            }
        } else {
            assertTrue(logic.phase == GameLogic.PH_LOST);
        }
    }
}
