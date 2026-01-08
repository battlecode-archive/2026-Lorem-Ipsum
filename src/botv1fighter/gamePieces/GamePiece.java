package botv1fighter.gamePieces;

import java.util.Random;

import battlecode.common.Direction;
import battlecode.common.GameActionException;
import battlecode.common.MapLocation;
import battlecode.common.RobotController;
import battlecode.common.Team;
import botv1fighter.utils.Constants;
import botv1fighter.utils.ReportInfo;

public class GamePiece {
    public RobotController rc;
    public Random rng;
    public MapLocation currentLocation;
    public Direction dir;
    public int mapHeight;
    public int mapWidth;
    public Team myTeam;
    GamePiece(RobotController rc) throws GameActionException{
        this.rc = rc;
        currentLocation = rc.getLocation();
        mapHeight = rc.getMapHeight();
        mapWidth = rc.getMapWidth();
        rng = new Random(rc.getID());
        dir = Constants.directions[rng.nextInt(Constants.directions.length)];
        myTeam = rc.getTeam();
        rc.turn(dir);
    }
    public void tick() throws GameActionException{

    }

    public int readArray(int bitNum, int numBits) throws GameActionException{
        int result = 0;

        int startIdx = bitNum / 10;
        int endIdx = (bitNum + numBits - 1) / 10;

        int shift = 0;

        for (int i = startIdx; i <= endIdx; i++) {
            int entry = rc.readSharedArray(i);

            int lo = (i == startIdx) ? bitNum % 10 : 0;
            int hi = (i == endIdx) ? (bitNum + numBits - 1) % 10 : 9;

            int width = hi - lo + 1;
            int mask = (1 << width) - 1;

            int bits = (entry >> lo) & mask;
            result |= bits << shift;

            shift += width;
        }

        return result;
    }
}
