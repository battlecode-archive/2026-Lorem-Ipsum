package botv0survivor2.gamePieces;


import battlecode.common.Direction;
import battlecode.common.GameActionException;
import battlecode.common.GameConstants;
import battlecode.common.MapInfo;
import battlecode.common.MapLocation;
import battlecode.common.RobotInfo;
import battlecode.common.UnitType;
import botv0survivor2.utils.Constants;
import botv0survivor2.utils.ReportInfo;
public class Soldier extends BabyRat {
    ReportInfo[] reports = new ReportInfo[Constants.MAX_REPORTS];
    int reportI = 0;
    int lastCatSighting = 0;
    int timeSpentScouting = 0;
    MapLocation enemySpawn;
    MapLocation targLoc;

    public Soldier(battlecode.common.RobotController rc) throws GameActionException{
        super(rc);
        setTarget();
        enemySpawn = new MapLocation(mapWidth - 1 -currentLocation.x,mapHeight - 1 - currentLocation.y);
    }
    public void setTarget(){
        //Enemy spawn or our rat king at random.
        if(rng.nextFloat() < Constants.SOLDIER_AGRESSIVENESS){
            //rush enemy king
            targLoc = enemySpawn;
        }else{
            targLoc = ourRatKing;
        }
    }

    public void tick() throws battlecode.common.GameActionException{
        updateSharedInformation();
        int rawCheese = rc.getRawCheese();
        if(rc.canTransferCheese(ourRatKing, rawCheese)){
            rc.transferCheese(ourRatKing, rawCheese);
            rSTATE = Constants.BABY_STATES.SCOUT;
            //System.out.println("Transfered " + (rawCheese + "") + " cheese. Switched to scout mode.");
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
            if(rc.canSenseLocation(cheeseTarget)){
                MapInfo a = rc.senseMapInfo(cheeseTarget);
                if(a.getCheeseAmount() == 0){
                    cheeseDistSq = -1;
                    rSTATE = Constants.BABY_STATES.SCOUT;
                    setTarget();
                }
            }
            if(rc.canPickUpCheese(cheeseTarget)){
                rc.pickUpCheese(cheeseTarget);
                cheeseDistSq = -1;
                rSTATE = Constants.BABY_STATES.SCOUT;
                //System.out.println("Switched to SCOUT state");
                rawCheese = rc.getRawCheese();
                if(rawCheese > Constants.MAX_RAW_CHEESE){
                    int removal = rawCheese-Constants.MAX_RAW_CHEESE;
                    for(Direction e: Constants.directions){
                        MapLocation dropLoc = currentLocation.add(e);
                        if(rc.canTransferCheese(dropLoc, removal)){
                            rc.transferCheese(dropLoc, removal);
                            rawCheese-=removal;
                            break;
                        }
                    }
                }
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
            if(rawCheese < Constants.MAX_RAW_CHEESE && mapInfo.getCheeseAmount() > 0){
                //collect cheese
                MapLocation theLoc = mapInfo.getMapLocation();
                int a = theLoc.distanceSquaredTo(currentLocation);
                if(rSTATE != Constants.BABY_STATES.REPORT && cheeseDistSq == -1 || a < cheeseDistSq){
                    cheeseTarget = theLoc;
                    cheeseDistSq = a;
                    rSTATE = Constants.BABY_STATES.MINE;
                    //System.out.println("Switched to MINE state");
                }
            }
        }

        RobotInfo[] nearbyBots = rc.senseNearbyRobots();
        for(RobotInfo bot: nearbyBots){
            if(bot.type == UnitType.CAT){
                //scouts run
                rSTATE = Constants.BABY_STATES.CAT;
                if(rc.canAttack(bot.location)){
                    rc.attack(bot.location);
                    rSTATE = Constants.BABY_STATES.CAT;
                }
            }
        }
    }
    
}
