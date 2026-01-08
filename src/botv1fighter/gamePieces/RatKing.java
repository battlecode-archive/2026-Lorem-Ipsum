package botv1fighter.gamePieces;

import javax.management.MBeanParameterInfo;
import javax.swing.plaf.metal.MetalComboBoxUI.MetalPropertyChangeListener;

import battlecode.common.Direction;
import battlecode.common.GameActionException;
import battlecode.common.GameConstants;
import battlecode.common.MapLocation;
import battlecode.common.Message;
import battlecode.common.RobotInfo;
import battlecode.common.UnitType;
import botv1fighter.utils.*;

public class RatKing extends GamePiece {
    int spawned = 0;
    public RatKing(battlecode.common.RobotController rc) throws GameActionException{
        super(rc);
    }
    int reportI = 0;
    int[] recievedReports = new int[50];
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

    public void writeLocation() throws GameActionException{
        writeArray(0, 6, currentLocation.x);
        writeArray(6, 6, currentLocation.y);
        //rc.writeSharedArray(0, currentLocation.x);
        //rc.writeSharedArray(1, currentLocation.y);
    }
    public void tick() throws GameActionException{
        MapLocation cat = null;
        RobotInfo[] nearbyBots = rc.senseNearbyRobots();
        for(RobotInfo bot: nearbyBots){
            if(bot.type == UnitType.CAT){
                //scouts run
                cat = bot.location;
                Direction e = bot.location.directionTo(currentLocation);
                if(rc.canMove(e)){
                    rc.move(e);
                    currentLocation.add(e);
                }
            }
        }
        if(cat != null && rc.canAttack(cat)){
            rc.attack(cat);
        }
        
        System.out.println("We havee " + (rc.getAllCheese()+"") + " cheese in stock");
        writeLocation();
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
        if(rc.getCurrentRatCost() < Constants.ALLOW_BUILD){
            System.out.println("H");
            while(spawned < Constants.MAX_SPAWNED_RATS && i < 10){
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
                for(int r: recievedReports){
                    if(r == stuff){
                        recievedAlready = true;
                        break;
                    }
                }
                if(!recievedAlready){
                    writeArray(Constants.RAT_KING_BIT_SIZE*Constants.RAT_KINGS + reportI*Constants.REPORT_BIT_SIZE, Constants.REPORT_BIT_SIZE, stuff);
                    System.out.println("RECIEVE & STORED REPORT");
                    recievedReports[i]=stuff;
                    reportI += 1;
                }else{
                    System.out.println("RECIEVED REPORT, DUPLICATE");
                }
            }else{
                System.out.println("RECIEVED REPORT, NO SPACE TO WRITE");
            }
        }
    }
}
