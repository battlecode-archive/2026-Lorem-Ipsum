package botv0survivor;

import battlecode.common.*;
import botv0survivor.gamePieces.GamePiece;
import botv0survivor.gamePieces.RatKing;
import botv0survivor.gamePieces.Scout;

public class RobotPlayer {
    static GamePiece thisPiece;

    @SuppressWarnings("unused")
    public static void run(RobotController rc) throws GameActionException {
        // Hello world! Standard output is very useful for debugging.
        // Everything you say here will be directly viewable in your terminal when you run a match!
        //System.out.println("I'm alive");

        // You can also use indicators to save debug notes in replays.
        //rc.setIndicatorString("Hello world!");
        switch(rc.getType()){
            case UnitType.RAT_KING:
                thisPiece = new RatKing(rc);
                break;
            case UnitType.BABY_RAT:
                thisPiece = new Scout(rc);
            default:
                break;
        }
        while (true) {
            try {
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
