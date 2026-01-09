package botv0survivor2;

import java.util.Random;

import battlecode.common.*;
import botv0survivor2.gamePieces.GamePiece;
import botv0survivor2.gamePieces.Miner;
import botv0survivor2.gamePieces.RatKing;
import botv0survivor2.gamePieces.Scout;
import botv0survivor2.gamePieces.Soldier;
import botv0survivor2.utils.Constants;

public class RobotPlayer {
    static GamePiece thisPiece;
    static int type; //0 = scout, 1 = miner, 2 = soldier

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
                Random a = new Random(rc.getID());
                float num = a.nextFloat();
                if(num < Constants.SCOUT_PROB){
                    //System.out.println("New Scout!");
                    thisPiece = new Scout(rc);
                }else if(num < Constants.SCOUT_PROB + Constants.MINE_PROB){
                    thisPiece = new Miner(rc);
                    //System.out.println("New Miner!");
                }else{
                    //System.out.println("New Soldier!");
                    thisPiece = new Soldier(rc);
                }
                break;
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
