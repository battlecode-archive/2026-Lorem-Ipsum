package botv0.gamePieces;

import battlecode.common.Direction;
import battlecode.common.GameConstants;
import battlecode.common.MapInfo;
import botv0.utils.Constants;
public class Scout extends GamePiece {
    public Scout(battlecode.common.RobotController rc) {
        super(rc);
    }

    public void tick() throws battlecode.common.GameActionException{
        Direction dir = Constants.directions[rng.nextInt(Constants.directions.length)];
        rc.turn(dir);
        if (rc.canMove(dir)) {
            rc.move(dir);
        }
        MapInfo[] mapInfos = rc.senseNearbyMapInfos(4);
        for (MapInfo mapInfo : mapInfos) {
            if(mapInfo.getCheeseAmount() > 0){
                rc.pickUpCheese(mapInfo.getMapLocation());
            }
        }
    }
    
}
