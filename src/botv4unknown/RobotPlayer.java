package botv4unknown;

import battlecode.common.*;
import botv4unknown.utils.RatKingInfo;
import botv4unknown.gamePieces.GamePiece;
import botv4unknown.gamePieces.Miner;
import botv4unknown.gamePieces.RatKing;
import botv4unknown.utils.Constants;

public class RobotPlayer {
    static GamePiece thisPiece;

    @SuppressWarnings("unused")
    public static void run(RobotController rc) throws GameActionException {
        Constants.load(); 
        // Hello world! Standard output is very useful for debugging.
        // Everything you say here will be directly viewable in your terminal when you run a match!
        //System.out.println("I'm alive");

        // You can also use indicators to save debug notes in replays.
        //rc.setIndicatorString("Hello world!");
        boolean wasBaby = false;
        switch(rc.getType()){
            case UnitType.RAT_KING:
                thisPiece = new RatKing(rc);
                break;
            case UnitType.BABY_RAT:
                thisPiece = new Miner(rc);
                wasBaby = true;
                break;
            default:
                break;
        }
        while (true) {
            try {
                if(wasBaby && rc.getType() == UnitType.RAT_KING){
                    RatKingInfo[] oldRatKingData = thisPiece.ourRatKing;
                    thisPiece = new RatKing(rc, oldRatKingData);
                    wasBaby = false;
                }
                thisPiece.tick();
            }
             catch (GameActionException e) {
                System.out.println("GameActionException");
                e.printStackTrace();

            } catch (Exception e) {
                System.out.println("Exception");
                e.printStackTrace();
            } finally {
                Clock.yield();
            }
        }
    }

}
