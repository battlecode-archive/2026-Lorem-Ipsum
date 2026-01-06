package botv0.gamePieces;

import battlecode.common.Direction;
import battlecode.common.GameActionException;
import battlecode.common.GameConstants;
import battlecode.common.MapLocation;
import botv0.Constants.*;

public class RatKing extends GamePiece {
    int spawned = 0;
    public RatKing(battlecode.common.RobotController rc) {
        super(rc);
    }
    public void tick() throws GameActionException{
        MapLocation currentLoc = rc.getLocation();
        if(spawned < Constants.MAX_SPAWNED_RATS){
            for(Direction dir : Constants.directions){
                MapLocation newLoc = currentLoc.translate(dir.dx*GameConstants.BUILD_DISTANCE_SQUARED, dir.dy*GameConstants.BUILD_DISTANCE_SQUARED);
                if(rc.canBuildRobot(newLoc)){
                    rc.buildRobot(newLoc);
                    spawned++;
                    break;
                }
            }
        }
    }
}
