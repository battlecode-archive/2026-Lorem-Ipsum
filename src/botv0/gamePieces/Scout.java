package botv0.gamePieces;

import battlecode.common.GameActionException;
import battlecode.common.GameConstants;
import battlecode.common.MapInfo;
import battlecode.common.MapLocation;
import botv0.utils.Constants;
public class Scout extends BabyRat {
    int cheeseDistSq = -1;
    MapLocation cheeseTarget;

    public Scout(battlecode.common.RobotController rc) throws GameActionException{
        super(rc);
    }

    public void tick() throws battlecode.common.GameActionException{
        int rawCheese = rc.getRawCheese();
        if(rc.canTransferCheese(ourRatKing, rawCheese)){
            rc.transferCheese(ourRatKing, rawCheese);
            rSTATE = Constants.BABY_STATES.SCOUT;
            System.out.println("Transfered " + (rawCheese + "") + " cheese. Switched to scout mode.");
        }
        
        updateMap();
        if(rSTATE == Constants.BABY_STATES.SCOUT){
            moveScout();
        }else if(rSTATE == Constants.BABY_STATES.MINE){
            moveToTarget(cheeseTarget);
            if(rc.canPickUpCheese(cheeseTarget)){
                rc.pickUpCheese(cheeseTarget);
                cheeseDistSq = -1;
                rSTATE = Constants.BABY_STATES.RETURN;
                System.out.println("Switched to RETURN state");
            }
        }else if(rSTATE == Constants.BABY_STATES.RETURN){
            moveToTarget(ourRatKing);
        }

        if(rc.canTurn())
            rc.turn(dir);

        MapInfo[] mapInfos = rc.senseNearbyMapInfos(4);
        for (MapInfo mapInfo : mapInfos) {
            if(mapInfo.getCheeseAmount() > 0){
                //collect cheese
                int a = mapInfo.getMapLocation().distanceSquaredTo(currentLocation);
                if(cheeseDistSq == -1 || a < cheeseDistSq){
                    cheeseTarget = mapInfo.getMapLocation();
                    rSTATE = Constants.BABY_STATES.MINE;
                    System.out.println("Switched to MINE state");
                }
            }
            if(mapInfo.hasCheeseMine()){
                //CHEESE MINE!!!!!!!!!!!!!!!!!!
            }
        }

        /*MapInfo[] mapInfos = rc.senseNearbyMapInfos(4);
        for (MapInfo mapInfo : mapInfos) {
            if(mapInfo.getCheeseAmount() > 0){
                rc.pickUpCheese(mapInfo.getMapLocation());
            }
        }*/
    }
    
}
