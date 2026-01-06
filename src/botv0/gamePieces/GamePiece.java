package botv0.gamePieces;

import java.util.Random;

import battlecode.common.GameActionException;
import battlecode.common.RobotController;

public class GamePiece {
    RobotController rc;
    Random rng = new Random(6147);
    GamePiece(RobotController rc){
        this.rc = rc;
    }
    public void tick() throws GameActionException{

    }
}
