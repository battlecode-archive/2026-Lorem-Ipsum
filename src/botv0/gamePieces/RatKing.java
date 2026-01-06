package botv0.gamePieces;

import battlecode.common.Direction;
import battlecode.common.GameActionException;
import battlecode.common.GameConstants;
import battlecode.common.MapLocation;
import botv0.utils.*;

public class RatKing extends GamePiece {
    int spawned = 0;
    public RatKing(battlecode.common.RobotController rc) throws GameActionException{
        super(rc);
    }

    public void writeLocation() throws GameActionException{
        rc.writeSharedArray(0, currentLocation.x);
        rc.writeSharedArray(1, currentLocation.y);
    }
    public void tick() throws GameActionException{
        System.out.println("We havee " + (rc.getAllCheese()+"") + " cheese in stock");
        writeLocation();
        MapLocation currentLoc = rc.getLocation();
        int i = 0; 
        while(spawned < Constants.MAX_SPAWNED_RATS && i < 10){
            Direction newDir = Constants.directions[rng.nextInt(Constants.directions.length)];
            MapLocation newLoc = currentLoc.translate(newDir.dx*GameConstants.BUILD_DISTANCE_SQUARED, newDir.dy*GameConstants.BUILD_DISTANCE_SQUARED);
            if(rc.canBuildRobot(newLoc)){
                rc.buildRobot(newLoc);
                spawned++;
                break;
            }
            i++;
        }
    }
}
