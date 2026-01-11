package botv1fighter3.gamePieces;

import battlecode.common.Direction;
import battlecode.common.GameActionException;
import battlecode.common.MapInfo;
import battlecode.common.MapLocation;
import battlecode.common.RobotInfo;
import battlecode.common.UnitType;
import botv1fighter3.utils.Constants;
import botv1fighter3.utils.Log;
import botv1fighter3.utils.Utils;

public class Miner extends BabyRat {
    int lastCatSighting = 0;
    int timeSpentScouting = 0;
    MapLocation enemySpawn;
    MapLocation targLoc;
    MapLocation enemyReportedLocation;
    boolean enemyReportedKing = false;
    int timeAttacking;
    MapLocation runCatLoc;

    public Miner(battlecode.common.RobotController rc) throws GameActionException{
        super(rc,false);
        setTarget();
        enemySpawn = new MapLocation(mapWidth - 1 -currentLocation.x,mapHeight - 1 - currentLocation.y);
    }
    public void setTarget(){
        if(mineI != 0){
            int dsq = -1;
            for(int i = 0; i < mineI; i++){
                int newDsq = currentLocation.distanceSquaredTo(mines[i]);
                if(dsq == -1 || newDsq<dsq){
                    targLoc = mines[i];
                    dsq = newDsq;
                }
            }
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
        attemptRatKing();
        updateSharedInformation();
        updateMap();
        int rawCheese = rc.getRawCheese();
        if(rc.canTransferCheese(nearestKing(), rawCheese)){
            rc.transferCheese(nearestKing(), rawCheese);
            rSTATE = Constants.BABY_STATES.SCOUT;
            Log.info("Transfered " + (rawCheese + "") + " cheese.");
            Log.stateChange(1, rSTATE);
            rawCheese = 0;
        }
        MapInfo[] mapInfos = rc.senseNearbyMapInfos(4);
        for (MapInfo mapInfo : mapInfos) {
            if(rawCheese < Constants.MAX_RAW_CHEESE && mapInfo.getCheeseAmount() > 0){
                //collect cheese
                MapLocation theLoc = mapInfo.getMapLocation();
                int a = theLoc.distanceSquaredTo(currentLocation);
                if(cheeseDistSq == -1 || a < cheeseDistSq){
                    cheeseTarget = theLoc;
                    cheeseDistSq = a;
                    rSTATE = Constants.BABY_STATES.MINE;
                    Log.stateChange(1, rSTATE);
                }
            }
        }
        if(rSTATE != Constants.BABY_STATES.RETURN && rawCheese >= Constants.MAX_RAW_CHEESE){
            //switch to return state
            cheeseDistSq = -1;
            rSTATE = Constants.BABY_STATES.RETURN;
            Log.stateChange(1, rSTATE);
        }

        RobotInfo[] nearbyBots = rc.senseNearbyRobots();
        int nearestEnemyDist = Integer.MAX_VALUE;
        for(RobotInfo bot: nearbyBots){
            int dist = currentLocation.distanceSquaredTo(bot.location);
            if(bot.type == UnitType.CAT){
                rSTATE = Constants.BABY_STATES.CAT;
                runCatLoc = bot.location;
                Log.stateChange(1, rSTATE);
            }else if(bot.team != myTeam){
                //Enemy
                if(nearestEnemyDist <= 4 /*(adjacent*/ || (!blockedTwoSteps(currentLocation,bot.location)) && dist < nearestEnemyDist){
                    rSTATE = Constants.BABY_STATES.ATTAK;
                    enemyReportedLocation = bot.location;
                    enemyReportedKing = bot.getType() == UnitType.RAT_KING;
                    nearestEnemyDist = (enemyReportedKing ? 0: dist);
                    Log.info("Enemy Spotted. Is rat king " + (enemyReportedKing ? "true" : "false") + " at x: " + (enemyReportedLocation.x + "") + " y: " + (enemyReportedLocation.y + ""));
                    Log.stateChange(1, rSTATE);
                    timeAttacking = 0;
                    if(rc.canAttack(bot.location)){
                        rc.attack(bot.location);
                    }
                }
            }else if(rSTATE == Constants.BABY_STATES.ATTAK){
                //no need to attack
                rSTATE = Constants.BABY_STATES.SCOUT;
                Log.stateChange(0, rSTATE);
                timeAttacking = 0;
            }
        }
        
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
                    Log.stateChange(1, rSTATE);
                    setTarget();
                }
                if(rc.canPickUpCheese(cheeseTarget)){
                    rc.pickUpCheese(cheeseTarget);
                    cheeseDistSq = -1;
                    rSTATE = Constants.BABY_STATES.RETURN;
                    Log.stateChange(1, rSTATE);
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
            }
        }else if(rSTATE == Constants.BABY_STATES.RETURN){
            moveToTarget(nearestKing());
        }else if(rSTATE == Constants.BABY_STATES.CAT){
            //MOVE TO ENEMY RAT KING
            if(currentLocation.distanceSquaredTo(enemySpawn) < Constants.CAT_LURE_DIST){
                moveToTarget(enemySpawn);
            }else{
                Direction d = currentLocation.directionTo(runCatLoc).rotateRight().rotateRight();
                moveAndUpdate(d);
            }
            lastCatSighting +=1;
            if(lastCatSighting >= Constants.SCOUT_CAT_LURE){
                lastCatSighting = 0;
                rSTATE = Constants.BABY_STATES.SCOUT;
                Log.stateChange(1, rSTATE);
            }
        }else if(rSTATE == Constants.BABY_STATES.ATTAK){
            timeAttacking +=1;
            if(timeAttacking >Constants.MAX_ATTACK_TIME){
                timeAttacking = 0;
                rSTATE = Constants.BABY_STATES.SCOUT;
                Log.stateChange(2, rSTATE);
            }
            if(rc.canTurn()){
                Direction d = currentLocation.directionTo(enemyReportedLocation);
                if(d != Direction.CENTER)
                    dir = currentLocation.directionTo(enemyReportedLocation);
                    rc.turn(dir);
            }
            MapLocation attackLoc;
            if(enemyReportedKing){ 
                attackLoc = Utils.closestCellx3(enemyReportedLocation, currentLocation);
            }else{
                attackLoc = enemyReportedLocation;
            }
            if(rc.canAttack(attackLoc)){
                rc.attack(attackLoc);
            }
            if(!blockedTwoSteps(currentLocation,enemyReportedLocation) || currentLocation.distanceSquaredTo(attackLoc) <=4){
                if(!(enemyReportedKing && Utils.isAdjacentToRatKing(currentLocation, enemyReportedLocation)))
                    moveToTarget(enemyReportedLocation);
            }else{
                rSTATE = Constants.BABY_STATES.SCOUT;
                Log.stateChange(2, rSTATE);
            }
        }
        if(rc.canTurn())
            rc.turn(dir);
    }
    
}
