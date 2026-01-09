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
public class Scout extends BabyRat {
    ReportInfo[] reports = new ReportInfo[Constants.MAX_REPORTS];
    int reportI = 0;
    int lastCatSighting = 0;
    int timeSpentScouting = 0;
    MapLocation enemySpawn;
    MapLocation targLoc;

    public Scout(battlecode.common.RobotController rc) throws GameActionException{
        super(rc);
        setTarget();
        enemySpawn = new MapLocation(mapWidth - 1 -currentLocation.x,mapHeight - 1 - currentLocation.y);
    }
    public void setTarget(){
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

    public void tick() throws battlecode.common.GameActionException{
        updateSharedInformation();
        int rawCheese = rc.getRawCheese();
        if(rc.canTransferCheese(ourRatKing, rawCheese)){
            rc.transferCheese(ourRatKing, rawCheese);
            rSTATE = Constants.BABY_STATES.SCOUT;
            //System.out.println("Transfered " + (rawCheese + "") + " cheese. Switched to scout mode.");
        }else{
            if(currentLocation.distanceSquaredTo(ourRatKing) < GameConstants.CHEESE_TRANSFER_RADIUS_SQUARED && rawCheese != 0){
                //System.out.println("So... this does not work");
                //System.out.println("Rawcheese: " + (rawCheese + "") + " State " + (rSTATE + "") + " Cooldown " + (rc.getActionCooldownTurns()) + " BotKing " + (ourRatKing.x + "") + " " + ("" + ourRatKing.y));
            }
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
                rSTATE = Constants.BABY_STATES.RETURN;
                //System.out.println("Switched to RETURN state");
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
        }else if(rSTATE == Constants.BABY_STATES.REPORT){
            moveToTarget(ourRatKing);
            if(ourRatKing.distanceSquaredTo(currentLocation) < GameConstants.SQUEAK_RADIUS_SQUARED && reportI != 0){
                reportI -= 1;
                int a = reports[reportI].encode();
                rc.squeak(a);
                //System.out.println(ReportInfo.decode(a).type);
                //System.out.println("REPORTED TO KING");
            }else if(reportI == 0){
                //System.out.println("REPORTS OVER. SWITCHING TO SCOUT MODE");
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
            if(mapInfo.hasCheeseMine()){
                //CHEESE MINE!!!!!!!!!!!!!!!!!!
                MapLocation theLoc = mapInfo.getMapLocation();
                boolean exists = false;
                for(int i = 0; i < mineI; i++){
                    if(mines[i].equals(theLoc)){
                        exists = true;
                        break;
                    }
                }
                if(!exists){
                    if(reportI < Constants.MAX_REPORTS){
                        rSTATE = Constants.BABY_STATES.REPORT;
                        ReportInfo report = new ReportInfo();
                        report.type = 1;
                        report.loc = theLoc;
                        reports[reportI] = report;
                        reportI += 1;
                        //System.out.println("New mine found. Switching to REPORT state");
                    }else{
                        //System.out.println("New mine found, but WAYY too manyr eports");
                    }
                }
            }
        }

        RobotInfo[] nearbyBots = rc.senseNearbyRobots();
        for(RobotInfo bot: nearbyBots){
            if(bot.type == UnitType.CAT){
                //scouts run
                rSTATE = Constants.BABY_STATES.CAT;
            }
            //REPORT
            /*if(bot.type == UnitType.RAT_KING && bot.getTeam() != myTeam){
                //ENEMY RAT KING!!!!!!!!!!!!!!!!!!
                MapLocation theLoc = bot.location;
                boolean exists = false;
                for(int i = 0; i < ratKingI; i++){
                    if(ratKingLoc[i].equals(theLoc)){
                        exists = true;
                        break;
                    }
                }
                if(!exists){
                    if(reportI < Constants.MAX_REPORTS){
                        rSTATE = Constants.BABY_STATES.REPORT;
                        ReportInfo report = new ReportInfo();
                        report.type = 3;
                        report.loc = theLoc;
                        report.id = bot.ID;
                        reports[reportI] = report;
                        reportI += 1;
                        System.out.println("New mine found. Switching to REPORT state");
                    }else{
                        System.out.println("New mine found, but WAYY too manyr eports");
                    }
                }            
            }*/
        }
    }
    
}
