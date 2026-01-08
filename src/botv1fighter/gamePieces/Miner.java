package botv1fighter.gamePieces;

import javax.swing.plaf.basic.BasicInternalFrameTitlePane.SystemMenuBar;

import battlecode.common.GameActionException;
import battlecode.common.GameConstants;
import battlecode.common.MapInfo;
import battlecode.common.MapLocation;
import battlecode.common.RobotInfo;
import battlecode.common.UnitType;
import botv1fighter.utils.Constants;
import botv1fighter.utils.ReportInfo;

public class Miner extends BabyRat {
    int cheeseDistSq = -1;
    MapLocation cheeseTarget;
    MapLocation targLoc;
    int lastCatSighting = 0;
    int timeSpentScouting = 0;
    MapLocation enemySpawn;

    public Miner(battlecode.common.RobotController rc) throws GameActionException{
        super(rc);
        setTarget();
        enemySpawn = new MapLocation(mapWidth - 1 -currentLocation.x,mapHeight - 1 - currentLocation.y);
    }
    public void setTarget(){
        if(mineI != 0){
            targLoc = mines[mineI-1];
        }else{
            int side = rng.nextInt(4); // 0=left,1=right,2=bottom,3=top

            switch (side) {
                case 0: // left
                    targLoc= new MapLocation(
                        rng.nextInt(Constants.SCOUT_BORDER_DIST),
                        rng.nextInt(mapHeight)
                    );
                    break;
                case 1: // right
                    targLoc= new MapLocation(
                        mapWidth - 1 - rng.nextInt(Constants.SCOUT_BORDER_DIST),
                        rng.nextInt(mapHeight)
                    );
                    break;
                case 2: // bottom
                    targLoc= new MapLocation(
                        rng.nextInt(mapWidth),
                        rng.nextInt(Constants.SCOUT_BORDER_DIST)
                    );
                    break;
                default: // top
                    targLoc= new MapLocation(
                        rng.nextInt(mapWidth),
                        mapHeight - 1 - rng.nextInt(Constants.SCOUT_BORDER_DIST)
                    );
                    break;
            }
        }
    }

    public void tick() throws battlecode.common.GameActionException{
        updateSharedInformation();
        int rawCheese = rc.getRawCheese();
        if(rc.canTransferCheese(ourRatKing, rawCheese)){
            rc.transferCheese(ourRatKing, rawCheese);
            rSTATE = Constants.BABY_STATES.SCOUT;
            System.out.println("Transfered " + (rawCheese + "") + " cheese. Switched to scout mode.");
        }
        
        updateMap();
        if(rSTATE == Constants.BABY_STATES.SCOUT){
            moveToTarget(targLoc);
            timeSpentScouting +=1;
            if(timeSpentScouting >= Constants.SCOUT_TARGET_RESET_TIME || currentLocation.distanceSquaredTo(targLoc) <= Constants.SCOUT_TARGET_RESET_LOC){
                timeSpentScouting = 0;
                setTarget();
            }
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
        }else if(rSTATE == Constants.BABY_STATES.CAT){
            //MOVE TO ENEMY RAT KING
            moveToTarget(enemySpawn);
            lastCatSighting +=1;
            if(lastCatSighting >= Constants.SCOUT_CAT_LURE){
                lastCatSighting = 0;
                rSTATE = Constants.BABY_STATES.SCOUT;
            }
        }
        if(rc.canTurn())
            rc.turn(dir);

        MapInfo[] mapInfos = rc.senseNearbyMapInfos(4);
        for (MapInfo mapInfo : mapInfos) {
            if(rawCheese <= Constants.MAX_RAW_CHEESE && mapInfo.getCheeseAmount() > 0){
                //collect cheese
                MapLocation theLoc = mapInfo.getMapLocation();
                int a = theLoc.distanceSquaredTo(currentLocation);
                if(rSTATE != Constants.BABY_STATES.REPORT && cheeseDistSq == -1 || a < cheeseDistSq){
                    cheeseTarget = theLoc;
                    cheeseDistSq = a;
                    rSTATE = Constants.BABY_STATES.MINE;
                    System.out.println("Switched to MINE state");
                }
            }
        }

        RobotInfo[] nearbyBots = rc.senseNearbyRobots();
        for(RobotInfo bot: nearbyBots){
            if(bot.type == UnitType.CAT){
                //scouts run
                rSTATE = Constants.BABY_STATES.CAT;
            }
        }
    }
    
}
