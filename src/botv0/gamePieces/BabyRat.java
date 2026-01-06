package botv0.gamePieces;


import battlecode.common.Direction;
import battlecode.common.GameActionException;
import battlecode.common.MapLocation;
import botv0.utils.Constants;
import botv0.utils.Utils;

public class BabyRat extends GamePiece {
    public int rSTATE = 0;
    public MapLocation ourRatKing;


    public byte[] tileState;

    public BabyRat(battlecode.common.RobotController rc) throws GameActionException{
        super(rc);
        int a = rc.getMapWidth() * rc.getMapHeight();
        tileState = new byte[a];
        ourRatKing = new MapLocation(rc.readSharedArray(0), rc.readSharedArray(1));
    }

    public void updateMap() throws GameActionException {
        for (MapLocation loc : rc.getAllLocationsWithinRadiusSquared(currentLocation, rc.getType().visionConeRadiusSquared)) {
            int i = Utils.idx(loc.x, loc.y, rc.getMapHeight());
            if (rc.canSenseLocation(loc)) {
                if (rc.senseMapInfo(loc).isDirt() || rc.senseMapInfo(loc).isWall()/*NEED SOMETHING HERE TO CHECK IF WALL OR DIRT */) {
                    tileState[i] = Constants.BLOCKED;
                } else {
                    tileState[i] = Constants.PASSABLE;
                }
            }
        }
    }

    public void moveScout() throws GameActionException {
        for (Direction d : Constants.CARDINALS) {
            MapLocation next = currentLocation.add(d);
            if (!Utils.inBounds(next.x, next.y, mapHeight, mapWidth)) continue;
            int idx = Utils.idx(next.x, next.y, mapHeight);
            if (tileState[idx] == Constants.UNKNOWN && rc.canMove(d)) {
                rc.move(d);
                currentLocation = currentLocation.add(d);
                dir = d;
                return;
            }
        }
        for (Direction d : Constants.CARDINALS) {
            MapLocation next = currentLocation.add(d);
            if (!Utils.inBounds(next.x, next.y, mapHeight, mapWidth)) continue;
            int idx = Utils.idx(next.x, next.y, mapHeight);
            if (tileState[idx] == Constants.PASSABLE && rc.canMove(d)) {
                rc.move(d);
                currentLocation = currentLocation.add(d);
                dir = d;
                return;
            }
        }
        rc.turn(dir);

        //move to any valid location
        // fallback: all neighbors blocked or off-map
        for (Direction d : Constants.CARDINALS) {
            MapLocation next = currentLocation.add(d);
            if (!Utils.inBounds(next.x, next.y, mapHeight, mapWidth)) continue;
            if (rc.canMove(d)) {
                rc.move(d);
                currentLocation = currentLocation.add(d);
                dir = d;
                return;
            }
        }
    }

    public void moveCheese(MapLocation target) throws GameActionException{
        Direction e = currentLocation.directionTo(target);
        if(rc.canMove(e)){
            rc.move(e);
            currentLocation = currentLocation.add(e);
            dir = e;
            rc.turn(e);
        }   
    }

// ------------------------------------------------------------------------
    // BUG NAVIGATION VARIABLES
    // ------------------------------------------------------------------------
    MapLocation bugTarget = null;
    MapLocation bugStartLocation = null;
    int bugStartDistSq = Integer.MAX_VALUE;
    boolean isBugging = false;
    boolean clockwise = true;
    Direction bugLastMoveDir = null;
    
    // Visited array to prevent circles. 
    // Size 3600 covers a 60x60 map (Utils.idx logic). Adjust if map is larger.
    boolean[] bugVisited = new boolean[3601]; 

    // Tolerance for M-Line. 0 is strict, 1 allows diagonal wiggle room.
    private static final int M_LINE_TOLERANCE = 1;

    // ------------------------------------------------------------------------
    // MOVEMENT METHOD
    // ------------------------------------------------------------------------
    public void moveToTarget(MapLocation target) throws GameActionException {
        if (currentLocation.equals(target)) return;

        // 0. CLOSE RANGE OVERRIDE (Prevent math errors at dist < 2)
        if (currentLocation.distanceSquaredTo(target) <= 2) {
            Direction d = currentLocation.directionTo(target);
            if (rc.canMove(d)) moveAndUpdate(d);
            else if (rc.canMove(d.rotateLeft())) moveAndUpdate(d.rotateLeft());
            else if (rc.canMove(d.rotateRight())) moveAndUpdate(d.rotateRight());
            return;
        }

        // 1. STATE RESET Check
        if (bugTarget == null || !bugTarget.equals(target)) {
            resetBugging(target);
        }

        int distToTarget = currentLocation.distanceSquaredTo(target);
        Direction dirToTarget = currentLocation.directionTo(target);

        // 2. DIRECT MODE
        if (!isBugging) {
            MapLocation nextStep = currentLocation.add(dirToTarget);
            
            // Check MAP only (ignore units)
            if (isPassable(nextStep)) {
                if (rc.canMove(dirToTarget)) {
                    moveAndUpdate(dirToTarget);
                } else {
                    // Path is correct, but blocked by unit. Wait/Turn.
                    rc.turn(dirToTarget);
                }
            } else {
                // Map is blocked by WALL. Start Bugging.
                startBugging(target);
                followWall();
            }
            return;
        }

        // 3. BUGGING MODE
        
        // LOOP CHECK: If we returned to start, the target is unreachable or we need to switch hands.
        if (currentLocation.equals(bugStartLocation)) {
            // We wrapped around. Flip direction and try again.
            // If we already flipped, we are trapped.
            // For now, just flip and clear history.
            clockwise = !clockwise;
            java.util.Arrays.fill(bugVisited, false); 
        }

        // EXIT CONDITION: Can we stop bugging?
        // A. Must be closer than when we started (strict progress)
        // B. Must be on the M-Line
        // C. The immediate next step must be passable on the map
        MapLocation nextDirect = currentLocation.add(dirToTarget);
        
        if (distToTarget < bugStartDistSq && isPassable(nextDirect)) {
            if (isOnMLine(currentLocation, bugStartLocation, target)) {
                if (rc.canMove(dirToTarget)) {
                    isBugging = false;
                    moveAndUpdate(dirToTarget);
                } else {
                    // Valid exit, but blocked by unit. Wait.
                    rc.turn(dirToTarget);
                }
                return;
            }
        }

        // If not exiting, follow the wall
        followWall();
    }

    // ------------------------------------------------------------------------
    // HELPERS
    // ------------------------------------------------------------------------

    private void followWall() throws GameActionException {
        if (bugLastMoveDir == null) bugLastMoveDir = this.dir;

        // Scan logic: Start "behind" us (relative to wall hand) and sweep forward
        Direction tryDir = clockwise 
            ? bugLastMoveDir.rotateLeft().rotateLeft() 
            : bugLastMoveDir.rotateRight().rotateRight();

        Direction bestDir = null;

        for (int i = 0; i < 8; i++) {
            MapLocation loc = currentLocation.add(tryDir);
            
            // We check isPassable (Map Walls)
            // AND we check if we've already visited this spot in this session (Avoid Loops)
            int idx = Utils.idx(loc.x, loc.y, mapHeight);
            
            if (isPassable(loc)) {
                // This is a candidate, but try to avoid visited tiles if possible
                // unless it's the only way out (dead end)
                if (!bugVisited[idx]) {
                    bestDir = tryDir;
                    break;
                } else if (bestDir == null) {
                    // Keep this as a backup if we have to backtrack
                    bestDir = tryDir;
                }
            }
            
            tryDir = clockwise ? tryDir.rotateRight() : tryDir.rotateLeft();
        }

        if (bestDir != null) {
            if (rc.canMove(bestDir)) {
                moveAndUpdate(bestDir);
                bugLastMoveDir = bestDir;
            } else {
                // Correct path, but unit is there. Wait.
                rc.turn(bestDir);
            }
        }
    }

    private void resetBugging(MapLocation target) {
        bugTarget = target;
        isBugging = false;
        bugStartLocation = null;
        bugStartDistSq = Integer.MAX_VALUE;
        // Clear visited array
        java.util.Arrays.fill(bugVisited, false);
    }

    private void startBugging(MapLocation target) {
        isBugging = true;
        bugStartLocation = currentLocation;
        bugStartDistSq = currentLocation.distanceSquaredTo(target);
        bugLastMoveDir = currentLocation.directionTo(target);
        clockwise = true; // Default to Left-Hand-Rule
        
        // Mark start as visited
        int idx = Utils.idx(currentLocation.x, currentLocation.y, mapHeight);
        if(idx >= 0 && idx < bugVisited.length) bugVisited[idx] = true;
    }

    private void moveAndUpdate(Direction d) throws GameActionException {
        rc.move(d);
        currentLocation = currentLocation.add(d);
        this.dir = d;
        rc.turn(d); // Update vision
        
        // Record history if bugging
        if (isBugging) {
            int idx = Utils.idx(currentLocation.x, currentLocation.y, mapHeight);
            if(idx >= 0 && idx < bugVisited.length) bugVisited[idx] = true;
        }
    }

    // Check Map (Terrain) only
    private boolean isPassable(MapLocation loc) {
        if (!Utils.inBounds(loc.x, loc.y, mapHeight, mapWidth)) return false;
        int idx = Utils.idx(loc.x, loc.y, mapHeight);
        return tileState[idx] != Constants.BLOCKED;
    }

    private boolean isOnMLine(MapLocation curr, MapLocation start, MapLocation end) {
        int minX = Math.min(start.x, end.x);
        int maxX = Math.max(start.x, end.x);
        int minY = Math.min(start.y, end.y);
        int maxY = Math.max(start.y, end.y);
        
        if (curr.x < minX || curr.x > maxX || curr.y < minY || curr.y > maxY) return false;

        long crossProduct = (long)(curr.y - start.y) * (end.x - start.x) 
                          - (long)(curr.x - start.x) * (end.y - start.y);
        return Math.abs(crossProduct) <= M_LINE_TOLERANCE;
    }
}
