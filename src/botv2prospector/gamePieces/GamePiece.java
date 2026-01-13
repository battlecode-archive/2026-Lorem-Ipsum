package botv2prospector.gamePieces;

import java.util.Random;

import battlecode.common.Direction;
import battlecode.common.GameActionException;
import battlecode.common.MapInfo;
import battlecode.common.MapLocation;
import battlecode.common.RobotController;
import battlecode.common.RobotInfo;
import battlecode.common.Team;
import battlecode.common.UnitType;
import botv2prospector.utils.Constants;
import botv2prospector.utils.Utils;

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

    /**
     * Checks if the path from start to end is clear by tracing the ray 
     * (simulating greedy movement) and checking tileState memory.
     * 
     * @param start         The starting location (usually rc.getLocation())
     * @param end           The target location we want to reach/access
     * @param canBreakDirt  True if the bot can dig through dirt obstacles
     * @return              true if the path is clear of Walls (and Dirt if we can't break it)
     */
    public boolean canGoStraight(MapLocation start, MapLocation end, boolean canBreakDirt) {
        MapLocation curr = start;

        // Limit loop to prevent infinite execution in weird cases, 
        // though strictly directionTo guarantees progress.
        int maxDist = Math.max(mapWidth, mapHeight) * 2; 

        for (int i = 0; i < maxDist; i++) {
            // If we have reached the target, the path is clear.
            // We usually treat the target tile as 'accessible' even if memory says dirt/wall
            // because an enemy bot implies it's actually passable (or they are flying).
            if (curr.equals(end)) {
                return true;
            }

            // Get the next step towards the target
            Direction dir = curr.directionTo(end);
            if (dir == Direction.CENTER) {
                return true; // We are already there
            }

            curr = curr.add(dir);

            // Don't check the target tile itself for obstacles, just the path *to* it.
            if (curr.equals(end)) {
                return true;
            }

            // Check bounds just in case
            if (!Utils.inBounds(curr.x, curr.y, mapHeight, mapWidth)) {
                return false;
            }

            // Check memory
            int idx = Utils.idx(curr.x, curr.y, mapHeight);
            byte state = tileState[idx];

            if (state == Constants.tileStates.WALL) {
                return false;
            }
            if (state == Constants.tileStates.DIRT && !canBreakDirt) {
                return false;
            }
            // If state is PASSABLE or 0 (unknown), we continue.
        }

        return false; // Should logically not be reached if maxDist is sufficient
    }
}
