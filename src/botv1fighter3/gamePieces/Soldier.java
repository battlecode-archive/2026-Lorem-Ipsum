package botv1fighter3.gamePieces;


import battlecode.common.Direction;
import battlecode.common.GameActionException;
import battlecode.common.MapInfo;
import battlecode.common.MapLocation;
import battlecode.common.RobotInfo;
import battlecode.common.UnitType;
import botv1fighter3.utils.Constants;
import botv1fighter3.utils.Log;
import botv1fighter3.utils.ReportInfo;
import botv1fighter3.utils.Utils;
public class Soldier extends BabyRat {
    ReportInfo[] reports = new ReportInfo[Constants.MAX_REPORTS];
    int reportI = 0;
    int lastCatSighting = 0;
    int timeSpentScouting = 0;
    int timeAttacking = 0;
    MapLocation enemySpawn;
    int targetKingI = -1; //-1 = enemy spawn, -2 = our king, 0-4 means enemy king confirmed lok
    MapLocation reportedLoc;
    boolean reportKing = false;

    public Soldier(battlecode.common.RobotController rc) throws GameActionException{
        super(rc,true);
        updateSharedInformation();
        enemySpawn = new MapLocation(mapWidth - 1 -currentLocation.x,mapHeight - 1 - currentLocation.y);
        setTarget();
    }
    public void setTarget(){
        //Enemy spawn or our rat king at random.
        if(rng.nextFloat() < Constants.SOLDIER_AGRESSIVENESS){
            //rush enemy king
            if(ratKingI != 0){
                //has a rat king repor
                targetKingI = rng.nextInt(ratKingI);
            }else{
                targetKingI = -1; //enemy spanw;
            }
        }else{
            targetKingI = -2;
        }
    }

    public void tick() throws battlecode.common.GameActionException{
        updateSharedInformation();
        updateMap();
        int rawCheese = rc.getRawCheese();
        if(rc.canTransferCheese(ourRatKing, rawCheese)){
            rc.transferCheese(ourRatKing, rawCheese);
            rSTATE = Constants.BABY_STATES.SCOUT;
            Log.info("Transfered " + (rawCheese + "") + " cheese. Switched to scout mode.");
            Log.stateChange(2, rSTATE);
        }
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
                    Log.stateChange(2, rSTATE);
                }
            }
        }

        RobotInfo[] nearbyBots = rc.senseNearbyRobots();
        currentLocation = rc.getLocation();
        int nearestEnemyDist = Integer.MAX_VALUE;
        for(RobotInfo bot: nearbyBots){
            int dist = currentLocation.distanceSquaredTo(bot.location);
            if(bot.type == UnitType.CAT){
                //scouts run
                rSTATE = Constants.BABY_STATES.CAT;
                Log.stateChange(2, rSTATE);
                MapLocation attackLoc = Utils.closestCell2x2(currentLocation, bot.location);
                if(rc.canAttack(attackLoc)){
                    rc.attack(attackLoc);
                }
            }else if(bot.team != myTeam){
                //Enemy
                if(nearestEnemyDist <= 4 /*(adjacent*/ || (!blockedTwoSteps(currentLocation,bot.location)) && dist < nearestEnemyDist){
                    rSTATE = Constants.BABY_STATES.ATTAK;
                    reportedLoc = bot.location;
                    reportKing = bot.getType() == UnitType.RAT_KING;
                    nearestEnemyDist = (reportKing ? 0: dist);
                    Log.info("Enemy Spotted. Is rat king " + (reportKing ? "true" : "false") + " at x: " + (reportedLoc.x + "") + " y: " + (reportedLoc.y + ""));
                    Log.stateChange(2, rSTATE);
                    timeAttacking = 0;
                    if(rc.canAttack(bot.location)){
                        rc.attack(bot.location);
                    }
                }
            }else if(rSTATE == Constants.BABY_STATES.ATTAK){
                //no need to attack
                rSTATE = Constants.BABY_STATES.SCOUT;
                Log.stateChange(2, rSTATE);
                timeAttacking = 0;
            }
        }

        MapLocation targLoc;
        switch(targetKingI){
            case -1: //enemy spanw
                targLoc = enemySpawn;
                break;
            case -2: //our king
                targLoc = ourRatKing;
                break;
            default:// other rat king
                targLoc = ratKingLoc[targetKingI];
                break;
        }

        if(rSTATE == Constants.BABY_STATES.SCOUT){
            if(targetKingI == -2){
                if(currentLocation.distanceSquaredTo(targLoc) <= Constants.SOLDIER_DEFENSE_DIST){
                    if(rc.canTurn()){
                        dir = dir.rotateRight();
                        rc.turn(dir);
                    }
                    /*if(rc.canPlaceCatTrap(currentLocation.add(dir))){
                        rc.placeCatTrap(currentLocation.add(dir));
                    }*/
                }else{
                    moveToTarget(targLoc);
                }
            }else{
                moveToTarget(targLoc);
            }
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
                    Log.stateChange(2, rSTATE);
                    setTarget();
                }
            }
            if(rc.canPickUpCheese(cheeseTarget)){
                rc.pickUpCheese(cheeseTarget);
                cheeseDistSq = -1;
                rSTATE = Constants.BABY_STATES.SCOUT;
                Log.stateChange(2, rSTATE);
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
                Log.stateChange(2, rSTATE);
            }
        }else if(rSTATE == Constants.BABY_STATES.ATTAK){
            timeAttacking +=1;
            if(timeAttacking >Constants.MAX_ATTACK_TIME){
                timeAttacking = 0;
                rSTATE = Constants.BABY_STATES.SCOUT;
                Log.stateChange(2, rSTATE);
            }
            if(rc.canTurn()){
                Direction d = currentLocation.directionTo(reportedLoc);
                if(d != Direction.CENTER)
                    dir = currentLocation.directionTo(reportedLoc);
                    rc.turn(dir);
            }
            MapLocation attackLoc;
            if(reportKing){ 
                attackLoc = Utils.closestCellx3(reportedLoc, currentLocation);
            }else{
                attackLoc = reportedLoc;
            }
            if(rc.canAttack(attackLoc)){
                rc.attack(attackLoc);
            }
            if(!blockedTwoSteps(currentLocation,reportedLoc) || currentLocation.distanceSquaredTo(attackLoc) <=4){
                if(!(reportKing && Utils.isAdjacentToRatKing(currentLocation, reportedLoc)))
                    moveToTarget(reportedLoc);
            }else{
                rSTATE = Constants.BABY_STATES.SCOUT;
                Log.stateChange(2, rSTATE);
            }
        }
        if(rc.canTurn())
            rc.turn(dir);
    }
    
}
