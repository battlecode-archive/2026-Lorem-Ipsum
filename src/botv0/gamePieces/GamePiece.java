package botv0.gamePieces;

import java.util.Random;

import battlecode.common.Direction;
import battlecode.common.GameActionException;
import battlecode.common.MapLocation;
import battlecode.common.RobotController;
import botv0.utils.Constants;

public class GamePiece {
    public RobotController rc;
    public Random rng;
    public MapLocation currentLocation;
    public Direction dir;
    public int mapHeight;
    public int mapWidth;
    GamePiece(RobotController rc) throws GameActionException{
        this.rc = rc;
        currentLocation = rc.getLocation();
        mapHeight = rc.getMapHeight();
        mapWidth = rc.getMapWidth();
        rng = new Random(rc.getID());
        dir = Constants.directions[rng.nextInt(Constants.directions.length)];
        rc.turn(dir);
    }
    public void tick() throws GameActionException{

    }
}
