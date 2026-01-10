package botv1fighter3.gamePieces;


import battlecode.common.Direction;
import battlecode.common.GameActionException;
import battlecode.common.GameConstants;
import battlecode.common.MapLocation;
import battlecode.common.Message;
import battlecode.common.RobotInfo;
import battlecode.common.UnitType;
import botv1fighter3.utils.*;
import botv1fighter3.utils.ReportInfo.DecodedObject;

public class RatKing extends GamePiece {
    int spawned = 0;
    public RatKing(battlecode.common.RobotController rc) throws GameActionException{
        super(rc);
    }
    int reportI = 0;
    DecodedObject[] recievedReports = new DecodedObject[50];
    public void writeArray(int bitNum, int numBits, int value) throws GameActionException{
        int startIdx = bitNum / 10;
        int endIdx = (bitNum + numBits - 1) / 10;

        int shift = 0;

        for (int i = startIdx; i <= endIdx; i++) {
            int entry = rc.readSharedArray(i);

            int lo = (i == startIdx) ? bitNum % 10 : 0;
            int hi = (i == endIdx) ? (bitNum + numBits - 1) % 10 : 9;

            int width = hi - lo + 1;
            int mask = ((1 << width) - 1) << lo;

            int bits = ((value >> shift) & ((1 << width) - 1)) << lo;

            // clear target region, then write
            entry = (entry & ~mask) | bits;

            rc.writeSharedArray(i, entry);

            shift += width;
        }
    }

    public void writeLocation(MapLocation c) throws GameActionException{
        writeArray(0, 6, c.x);
        writeArray(6, 6, c.y);
        //rc.writeSharedArray(0, currentLocation.x);
        //rc.writeSharedArray(1, currentLocation.y);
    }
    public void tick() throws GameActionException{
        MapLocation cat = null;
        RobotInfo[] nearbyBots = rc.senseNearbyRobots();
        MapLocation c = rc.getLocation();
        for(RobotInfo bot: nearbyBots){
            if(bot.type == UnitType.CAT){
                cat = bot.location;
                if(rc.canAttack(bot.location)){
                    rc.attack(bot.location);
                }
                Direction e = bot.location.directionTo(c);
                if(rc.canMove(e)){
                    rc.move(e);
                }
                MapLocation loc = Utils.closestCell5x5(rc.getLocation(), bot.location);
                if(rc.canPlaceDirt(loc)){
                    rc.placeDirt(loc);
                }
            }else if(bot.team != myTeam){
                cat = bot.location;
                if(rc.canAttack(bot.location)){
                    rc.attack(bot.location);
                }
                Direction e = bot.location.directionTo(c);
                if(rc.canMove(e)){
                    rc.move(e);
                }
                MapLocation loc = Utils.closestCell5x5(rc.getLocation(), bot.location);
                if(rc.canPlaceDirt(loc)){
                    rc.placeDirt(loc);
                }
            }
        }
        c = rc.getLocation();
        if(cat != null && rc.canAttack(cat)){
            rc.attack(cat);
        }
        Log.info("We havee " + (rc.getAllCheese()+"") + " cheese in stock. Current cost to spawn rat: " + (rc.getCurrentRatCost() + ""));
        writeLocation(c);
        MapLocation currentLoc = rc.getLocation();
        int i = 0; 
        while(spawned < Constants.MAX_SPAWNED_RATS && i < 10){
            Direction newDir = Constants.directions[rng.nextInt(Constants.directions.length)];
            MapLocation newLoc = currentLoc.translate(newDir.dx*GameConstants.BUILD_DISTANCE_SQUARED, newDir.dy*GameConstants.BUILD_DISTANCE_SQUARED);
            if(rc.canBuildRat(newLoc)){
                rc.buildRat(newLoc);
                spawned++;
                break;
            }
            i++;
        }
        i = 0; 
        if(rc.getCurrentRatCost() <= Constants.ALLOW_BUILD && rc.getAllCheese() > Constants.MINIMUM_TO_BUILD){
            while(i < 10){
                Direction newDir = Constants.directions[rng.nextInt(Constants.directions.length)];
                MapLocation newLoc = currentLoc.translate(newDir.dx*GameConstants.BUILD_DISTANCE_SQUARED, newDir.dy*GameConstants.BUILD_DISTANCE_SQUARED);
                if(rc.canBuildRat(newLoc)){
                    rc.buildRat(newLoc);
                    break;
                }
                i++;
            }
        }
        Message[] messages = rc.readSqueaks(rc.getRoundNum() -1);
        for(Message message: messages){
            if(Constants.RAT_KING_BIT_SIZE*Constants.RAT_KINGS + reportI*Constants.REPORT_BIT_SIZE + Constants.REPORT_BIT_SIZE < 640){
                int stuff = message.getBytes();
                boolean recievedAlready = false;
                DecodedObject daReport = ReportInfo.decode(stuff);
                int j = 0;
                switch(daReport.type){
                    case 1:
                        //Gold mine
                        for(j = 0; j < reportI; j++){
                            DecodedObject r = recievedReports[j];
                            if(r.loc.equals(daReport.loc)){
                                recievedAlready = true;
                                break;
                            }
                            j+=1;
                        }
                        break;
                    case 2:
                        //cat
                        //Should not happen for now
                        break;
                    case 3:
                        for(j = 0; j < reportI; j++){
                            DecodedObject r = recievedReports[j];
                            if(r.id == daReport.id){
                                recievedAlready = true;
                                break;
                            }
                        }
                        break;
                    default:
                        Log.warn("This is very wierd... recieved report that doesn't exist?");
                }
                if(!recievedAlready){
                    writeArray(Constants.RAT_KING_BIT_SIZE*Constants.RAT_KINGS + reportI*Constants.REPORT_BIT_SIZE, Constants.REPORT_BIT_SIZE, stuff);
                    Log.info("RECIEVE & STORED REPORT");
                    recievedReports[j]=daReport;
                    reportI += 1;
                }else{
                    if(daReport.type == 3){
                        writeArray(Constants.RAT_KING_BIT_SIZE*Constants.RAT_KINGS + j*Constants.REPORT_BIT_SIZE, Constants.REPORT_BIT_SIZE, stuff);
                    }else{
                        Log.info("RECIEVED REPORT, DUPLICATE");
                    }
                }
            }else{
                Log.info("RECIEVED REPORT, NO SPACE TO WRITE");
            }
        }
    }
}
