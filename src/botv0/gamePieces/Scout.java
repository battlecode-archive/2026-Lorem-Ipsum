package botv0.gamePieces;

import javax.swing.plaf.basic.BasicInternalFrameTitlePane.SystemMenuBar;

import battlecode.common.GameActionException;
import battlecode.common.GameConstants;
import battlecode.common.MapInfo;
import battlecode.common.MapLocation;
import battlecode.common.RobotInfo;
import battlecode.common.UnitType;
import botv0.utils.Constants;
import botv0.utils.ReportInfo;
public class Scout extends BabyRat {
    int cheeseDistSq = -1;
    MapLocation cheeseTarget;
    ReportInfo[] reports = new ReportInfo[Constants.MAX_REPORTS];
    int reportI = 0;
    MapLocation targLoc;

    public Scout(battlecode.common.RobotController rc) throws GameActionException{
        super(rc);
        targLoc = new MapLocation(mapWidth - 1 -currentLocation.x,mapHeight - 1 - currentLocation.y);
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
            //Run?
            
        }else if(rSTATE == Constants.BABY_STATES.REPORT){
            moveToTarget(ourRatKing);
            if(ourRatKing.distanceSquaredTo(currentLocation) < GameConstants.SQUEAK_RADIUS_SQUARED && reportI != 0){
                reportI -= 1;
                int a = reports[reportI].encode();
                rc.squeak(a);
                System.out.println(ReportInfo.decode(a).type);
                System.out.println("REPORTED TO KING");
            }else if(reportI == 0){
                System.out.println("REPORTS OVER. SWITCHING TO SCOUT MODE");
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
                        System.out.println("New mine found. Switching to REPORT state");
                    }else{
                        System.out.println("New mine found, but WAYY too manyr eports");
                    }
                }
            }
        }

        RobotInfo[] nearbyBots = rc.senseNearbyRobots();
        for(RobotInfo bot: nearbyBots){
            if(bot.type == UnitType.CAT){
                
            }
        }
    }
    
}
