package botv0survivor2.gamePieces;


import battlecode.common.Direction;
import battlecode.common.GameActionException;
import battlecode.common.MapLocation;
import botv1fighter.utils.Constants;
import botv1fighter.utils.ReportInfo;
import botv1fighter.utils.ReportInfo.DecodedObject;
import botv1fighter.utils.Utils;

public class BabyRat extends GamePiece {
    public int rSTATE = Constants.BABY_STATES.SCOUT;
    public MapLocation ourRatKing;
    public MapLocation[] mines = new MapLocation[10];
    public MapLocation[] catLoc = new MapLocation[10];
    public MapLocation[] ratKingLoc = new MapLocation[6];
    int mineI = 0;
    int catI = 0;
    int ratKingI = 0;
    int cheeseDistSq = -1;
    MapLocation cheeseTarget;

    public byte[] tileState;

    public BabyRat(battlecode.common.RobotController rc) throws GameActionException{
        super(rc);
        int a = rc.getMapWidth() * rc.getMapHeight();
        tileState = new byte[a];
    }

    public void updateSharedInformation() throws GameActionException{
        currentLocation = rc.getLocation();
        MapLocation e = new MapLocation(readArray(0, 6), readArray(6, 6));
        if(!e.equals(ourRatKing)){
            //System.out.println("Rat king moved!");
            ourRatKing = e;
        }
        for(int i = 0; i < 50; i++){
            if(Constants.RAT_KING_BIT_SIZE*Constants.RAT_KINGS + i*Constants.REPORT_BIT_SIZE + Constants.REPORT_BIT_SIZE >= 640) break;
            int info = readArray(Constants.RAT_KING_BIT_SIZE*Constants.RAT_KINGS+i*Constants.REPORT_BIT_SIZE, Constants.REPORT_BIT_SIZE);
            DecodedObject a = ReportInfo.decode(info);
            //System.out.println(Integer.toBinaryString(info));
            //System.out.println(a.type);
            if(a.type == 0){
                break;
            }else{
                if(a.type == 1){
                    //Gold Mine!
                    boolean exists = false;
                    for(MapLocation loc: mines){
                        if (a.loc.equals(loc)){
                            exists = true;
                            break;
                        }
                    }
                    if(!exists){
                        //System.out.println("NEW MINE RECIEVED!");
                        if(mineI<10){
                            mines[mineI] = a.loc;
                            mineI += 1;
                        }else{
                            //System.out.println("Too many mines ts cooked");
                        }
                    }

                }else if(a.type == 2){
                    //Gold Mine!
                    boolean exists = false;
                    for(MapLocation loc: catLoc){
                        if (a.loc.equals(loc)){
                            exists = true;
                            break;
                        }
                    }
                    if(!exists){
                        //System.out.println("NEW CAT LOC RECIEVED!");
                        if(catI<10){
                            catLoc[catI] = a.loc;
                            catI += 1;
                        }else{
                            //System.out.println("Too many cats ts cooked");
                        }
                    }

                }else if(a.type == 3){
                    //Gold Mine!
                    boolean exists = false;
                    for(MapLocation loc: ratKingLoc){
                        if (a.loc.equals(loc)){
                            exists = true;
                            break;
                        }
                    }
                    if(!exists){
                        //System.out.println("NEW RAT KING LOC RECIEVED!");
                        if(ratKingI<6){
                            ratKingLoc[ratKingI] = a.loc;
                            ratKingI += 1;
                        }else{
                            //System.out.println("Too many Rat Kings ts cooked");
                        }
                    }

                }
            }
        }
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

    /*public void moveScout() throws GameActionException {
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
    }*/


// ------------------------------------------------------------------------
    // BUG NAVIGATION VARIABLES
    // ------------------------------------------------------------------------
    MapLocation bugTarget = null;
    MapLocation bugStartLocation = null;
    int bugStartDistSq = Integer.MAX_VALUE;
    boolean isBugging = false;
    boolean clockwise = true;
    Direction bugLastMoveDir = null;
    
    // Safety for loops and stuck blobs
    boolean[] bugVisited = new boolean[3601]; 
    int stuckTurns = 0; // NEW: Counts turns we failed to move
    MapLocation lastLoc = null; // NEW: To track if we actually moved

    private static final int M_LINE_TOLERANCE = 1;

    // ------------------------------------------------------------------------
    // MOVEMENT METHOD
    // ------------------------------------------------------------------------
    public void moveToTarget(MapLocation target) throws GameActionException {
        if (currentLocation.equals(target)){ 
            if(rSTATE == Constants.BABY_STATES.MINE){
                dir = dir.rotateRight();
                rc.turn(dir);
            }
            return;
        }

        // 1. STUCK DETECTION (Anti-Blob Logic)
        if (lastLoc != null && lastLoc.equals(currentLocation)) {
            stuckTurns++;
        } else {
            stuckTurns = 0;
            lastLoc = currentLocation;
        }

        // If we are stuck in a blob for > 2 turns, move RANDOMLY to break it
        if (stuckTurns > 2) {
            if (tryMove(Constants.directions[rng.nextInt(Constants.directions.length)])) {
                stuckTurns = 0;
                return; 
            }
        }

        // 2. STATE RESET Check
        if (bugTarget == null || !bugTarget.equals(target)) {
            resetBugging(target);
        }

        int distToTarget = currentLocation.distanceSquaredTo(target);
        Direction dirToTarget = currentLocation.directionTo(target);

        // 3. CLOSE RANGE (Just step on it)
        if (distToTarget <= 2) {
            if (!tryMove(dirToTarget)) {
                // If blocked by friend, just wait/turn
                if(rc.canMove(dirToTarget)) rc.move(dirToTarget); 
            }
            return;
        }

        // DIRECT MODE
        if (!isBugging) {
            MapLocation nextStep = currentLocation.add(dirToTarget);

            if (isHardBlocked(nextStep)) {
                // True wall → bug
                startBugging(target);
                followWall();
            } else {
                // Not a wall → robot congestion or free
                if (!tryMove(dirToTarget)) {
                    // IMPORTANT: DO NOT BUG
                    // Just turn or wait
                    rc.turn(dirToTarget);
                }
            }
            return;
        }


        // 5. BUGGING MODE
        
        // Loop Check
        if (currentLocation.equals(bugStartLocation) && stuckTurns == 0) {
            clockwise = !clockwise; // Flip direction
            java.util.Arrays.fill(bugVisited, false); 
        }

        // Exit Condition (M-Line)
        MapLocation nextDirect = currentLocation.add(dirToTarget);
        if (distToTarget < bugStartDistSq && isPassable(nextDirect)) {
            if (isOnMLine(currentLocation, bugStartLocation, target)) {
                // Try to exit. Use tryMove to avoid getting blocked by a single friend.
                if (tryMove(dirToTarget)) {
                    isBugging = false;
                } else {
                    rc.turn(dirToTarget);
                }
                return;
            }
        }

        followWall();
    }

    // ------------------------------------------------------------------------
    // HELPERS
    // ------------------------------------------------------------------------

    private void followWall() throws GameActionException {
        if (bugLastMoveDir == null) bugLastMoveDir = this.dir;

        Direction tryDir = clockwise 
            ? bugLastMoveDir.rotateLeft().rotateLeft() 
            : bugLastMoveDir.rotateRight().rotateRight();

        Direction bestDir = null;

        // Find the "Perfect" Bug Path based on Walls
        for (int i = 0; i < 8; i++) {
            MapLocation loc = currentLocation.add(tryDir);
            int idx = Utils.idx(loc.x, loc.y, mapHeight);
            
            if (isPassable(loc)) {
                if (!bugVisited[idx]) {
                    bestDir = tryDir;
                    break;
                } else if (bestDir == null) {
                    bestDir = tryDir;
                }
            }
            tryDir = clockwise ? tryDir.rotateRight() : tryDir.rotateLeft();
        }

        if (bestDir != null) {
            // ANTI-BUMPING LOGIC:
            // 1. Try the perfect direction
            MapLocation next = currentLocation.add(bestDir);
            if (!isHardBlocked(next)) {
                if (rc.canMove(bestDir)) {
                    moveAndUpdate(bestDir);
                    bugLastMoveDir = bestDir;
                } else {
                    // Robot in the way → WAIT, do not rotate bug direction
                    rc.turn(bestDir);
                }
            }
            // 2. If blocked by friend, try slightly wider (offset 1)
            // This creates a "double lane" around the wall
            else {
                Direction wideDir = clockwise ? bestDir.rotateLeft() : bestDir.rotateRight();
                if (rc.canMove(wideDir) && isPassable(currentLocation.add(wideDir))) {
                    moveAndUpdate(wideDir);
                    // Do NOT update bugLastMoveDir to this wide dir, 
                    // or we might lose the wall reference. Keep the "ideal" one.
                    bugLastMoveDir = bestDir; 
                } else {
                    // 3. Completely blocked. Wait.
                    rc.turn(bestDir);
                }
            }
        }
    }

    // NEW: Tries center, then left/right. Returns true if moved.
    private boolean tryMove(Direction d) throws GameActionException {
        if (rc.canMove(d)) {
            return moveAndUpdate(d);
        }
        if (rc.canMove(d.rotateLeft())) {
            return moveAndUpdate(d.rotateLeft());
        }
        if (rc.canMove(d.rotateRight())) {
            return moveAndUpdate(d.rotateRight());
        }
        return false;
    }

    private void resetBugging(MapLocation target) {
        bugTarget = target;
        isBugging = false;
        bugStartLocation = null;
        bugStartDistSq = Integer.MAX_VALUE;
        java.util.Arrays.fill(bugVisited, false);
        stuckTurns = 0;
    }

    private void startBugging(MapLocation target) {
        isBugging = true;
        bugStartLocation = currentLocation;
        bugStartDistSq = currentLocation.distanceSquaredTo(target);
        bugLastMoveDir = currentLocation.directionTo(target);
        clockwise = true; 
        int idx = Utils.idx(currentLocation.x, currentLocation.y, mapHeight);
        if(idx >= 0 && idx < bugVisited.length) bugVisited[idx] = true;
    }

    private  boolean moveAndUpdate(Direction d) throws GameActionException {
        if(!rc.canMove(d)) return false;
        if(cheeseDistSq != -1){
            cheeseDistSq = cheeseDistSq + 2*(d.dx*(currentLocation.x-cheeseTarget.x) + d.dy*(currentLocation.y-cheeseTarget.y)) + d.dx*d.dx + d.dy*d.dy;
        }
        rc.move(d);
        currentLocation = currentLocation.add(d);
        this.dir = d;
        // rc.turn(d); // Optional depending on bytecode
        
        if (isBugging) {
            int idx = Utils.idx(currentLocation.x, currentLocation.y, mapHeight);
            if(idx >= 0 && idx < bugVisited.length) bugVisited[idx] = true;
        }
        return true;
    }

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

    private boolean isHardBlocked(MapLocation loc) {
        if (!Utils.inBounds(loc.x, loc.y, mapHeight, mapWidth)) return true;
        int idx = Utils.idx(loc.x, loc.y, mapHeight);
        return tileState[idx] == Constants.BLOCKED;
    }
    
    boolean blockedTwoSteps(MapLocation from, MapLocation to) {
        for (Direction d : Constants.directions) {
            if (!rc.canMove(d)) continue;
            MapLocation next = from.add(d);

            Direction d2 = next.directionTo(to);
            if (rc.canMove(d2)) return false;
        }
        return true;
    }
}
