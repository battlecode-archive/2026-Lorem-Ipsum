package botv1fighter4RUSH.gamePieces;

import java.util.Random;

import battlecode.common.Direction;
import battlecode.common.GameActionException;
import battlecode.common.MapInfo;
import battlecode.common.MapLocation;
import battlecode.common.RobotController;
import battlecode.common.RobotInfo;
import battlecode.common.Team;
import battlecode.common.UnitType;
import botv1fighter4RUSH.utils.Constants;
import botv1fighter4RUSH.utils.Utils;

public class GamePiece {
    public RobotController rc;
    public Random rng;
    public MapLocation currentLocation;
    public Direction dir;
    public int mapHeight;
    public int mapWidth;
    public Team myTeam;
    public byte[] tileState;

    GamePiece(RobotController rc) throws GameActionException {
        this.rc = rc;
        currentLocation = rc.getLocation();
        mapHeight = rc.getMapHeight();
        mapWidth = rc.getMapWidth();
        rng = new Random(rc.getID() * mapHeight * mapWidth);
        dir = Constants.directions[rng.nextInt(Constants.directions.length)];
        myTeam = rc.getTeam();
        rc.turn(dir);
        int a = rc.getMapWidth() * rc.getMapHeight();
        tileState = new byte[a];
    }

    public void tick() throws GameActionException {

    }

    public int readArray(int bitNum, int numBits) throws GameActionException {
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

    public void handleMap(MapInfo[] mapInfos, int rawCheese) throws GameActionException {
        for (MapInfo info : mapInfos) {
            MapLocation theLoc = info.getMapLocation();
            int i = Utils.idx(theLoc.x, theLoc.y, rc.getMapHeight());
            if (info.isWall()) {
                tileState[i] = Constants.tileStates.WALL;
            } else if (info.isDirt()) {
                tileState[i] = Constants.tileStates.DIRT;
            } else {
                tileState[i] = Constants.tileStates.PASSABLE;
            }
            if ((rawCheese == -1 || rawCheese < Constants.MAX_RAW_CHEESE) && info.getCheeseAmount() > 0) {
                // collect cheese
                if (rc.canPickUpCheese(theLoc)) {
                    rc.pickUpCheese(theLoc);
                }
            }
        }
    }

    public static Direction escapeFromThreats(RobotController rc, RobotInfo[] enemies) throws GameActionException {
        MapLocation me = rc.getLocation();
        int dx = 0, dy = 0;

        for (RobotInfo e : enemies) {
            int w = (e.type == UnitType.CAT) ? 3 : 1; // cats are scarier
            dx += w * (me.x - e.location.x);
            dy += w * (me.y - e.location.y);
        }

        if (dx == 0 && dy == 0)
            return Direction.CENTER;

        Direction best = Direction.CENTER;
        int bestScore = -999;

        for (Direction d : Direction.values()) {
            if (!rc.canMove(d))
                continue;
            MapLocation n = me.add(d);
            int score = 0;
            for (RobotInfo e : enemies) {
                score += n.distanceSquaredTo(e.location);
            }
            if (score > bestScore) {
                bestScore = score;
                best = d;
            }
        }
        return best;
    }

    public Direction bestEscapeDir(RobotController rc, RobotInfo[] threats)
            throws GameActionException {

        MapLocation me = rc.getLocation();
        Direction best = Direction.CENTER;
        int bestScore = -1;

        for (Direction d : Direction.values()) {
            if (d == Direction.CENTER || !rc.canMove(d))
                continue;

            MapLocation n = me.add(d);
            int score = 0;

            for (RobotInfo e : threats) {
                int dist = n.distanceSquaredTo(e.location);
                int w = (e.type == UnitType.CAT) ? 4 : 1;
                score += w * dist;
            }

            if (score > bestScore) {
                bestScore = score;
                best = d;
            }
        }
        return best;
    }

    public Direction bugEscape(RobotController rc, Direction desired)
            throws GameActionException {

        Direction d = desired;
        for (int i = 0; i < 8; i++) {
            if (rc.canMove(d))
                return d;
            d = d.rotateLeft();
        }
        return Direction.CENTER;
    }
}
