package botv1fighter3.gamePieces;


import battlecode.common.Direction;
import battlecode.common.GameActionException;
import battlecode.common.MapLocation;
import battlecode.common.RobotInfo;
import botv1fighter3.utils.Constants;
import botv1fighter3.utils.Log;
import botv1fighter3.utils.ReportInfo;
import botv1fighter3.utils.ReportInfo.DecodedObject;
import botv1fighter3.utils.Utils;

public class BabyRat extends GamePiece {
    public int rSTATE = Constants.BABY_STATES.SCOUT;
    public MapLocation[] ourRatKing;
    public MapLocation[] mines = new MapLocation[10];
    public MapLocation[] catLoc = new MapLocation[10];
    public MapLocation[] ratKingLoc = new MapLocation[6];
    public int[] ratKingsid = new int[6];
    int mineI = 0;
    int catI = 0;
    int ratKingI = 0;
    int cheeseDistSq = -1;
    MapLocation cheeseTarget;
    boolean canBreakDirt;

    public BabyRat(battlecode.common.RobotController rc, boolean cb) throws GameActionException{
        super(rc);
        this.canBreakDirt = cb;
        ourRatKing = new MapLocation[6];
    }

    public void updateSharedInformation() throws GameActionException{
        this.currentLocation = rc.getLocation();
        for(int i = 0; i < 5; i++){
            MapLocation e = new MapLocation(readArray(i*Constants.RAT_KING_BIT_SIZE, 6), readArray(i*Constants.RAT_KING_BIT_SIZE+6, 6));
            if(ourRatKing[i] == null || !e.equals(ourRatKing[i])){
                ourRatKing[i] = e;
            }
        }
        for(int i = 0; i < 50; i++){
            if(Constants.RAT_KING_BIT_SIZE*Constants.RAT_KINGS + i*Constants.REPORT_BIT_SIZE + Constants.REPORT_BIT_SIZE >= 640) break;
            int info = readArray(Constants.RAT_KING_BIT_SIZE*Constants.RAT_KINGS+i*Constants.REPORT_BIT_SIZE, Constants.REPORT_BIT_SIZE);
            DecodedObject a = ReportInfo.decode(info);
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
                        if(mineI<10){
                            mines[mineI] = a.loc;
                            mineI += 1;
                        }else{
                            Log.warn("Too many mines ts cooked");
                        }
                    }

                }else if(a.type == 2){
                    //Cats!
                    boolean exists = false;
                    for(MapLocation loc: catLoc){
                        if (a.loc.equals(loc)){
                            exists = true;
                            break;
                        }
                    }
                    if(!exists){
                        if(catI<10){
                            catLoc[catI] = a.loc;
                            catI += 1;
                        }else{
                            Log.warn("Too many cats ts cooked");
                        }
                    }

                }else if(a.type == 3){
                    //Rat King!
                    boolean exists = false;
                    for(int id: ratKingsid){
                        if (a.id == id){
                            exists = true;
                            break;
                        }
                    }
                    if(!exists){
                        if(ratKingI<6){
                            ratKingLoc[ratKingI] = a.loc;
                            ratKingI += 1;
                        }else{
                            Log.warn("Too many Rat Kings ts cooked");
                        }
                    }else{
                        //update new    
                        for(int j = 0; j < ratKingI; j++){
                            if(ratKingsid[j] == a.id){
                                ratKingLoc[j] = a.loc;
                                break;
                            }
                        }
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------------
    // Combat
    // ------------------------------------------------------------------------
    //Type: 0 = baby rat, 1 = cat, 2 = rat king
    public void attemptAttack(int targetType, MapLocation loc) throws GameActionException{
        RobotInfo[] info = rc.senseNearbyRobots(loc,1, myTeam.opponent());
        if(info.length != 0){
            RobotInfo eRobot = info[0];
            int cheese = Utils.calculateCheeseNeeded(eRobot.health);
            if(cheese <= Constants.MAX_CHEESE_PER_ATTACK){
                if(rc.canAttack(loc,cheese)){
                    rc.attack(loc,cheese);
                }
            }else if(rc.canAttack(loc)){
                rc.attack(loc);
            }
        }else{
            return;
        }
    }



// ------------------------------------------------------------------------
    // BUG NAVIGATION VARIABLES
    // ------------------------------------------------------------------------
    private MapLocation bugTarget = null;
    private MapLocation bugStartLocation = null;
    private int bugStartDistSq = Integer.MAX_VALUE;
    private boolean isBugging = false;
    private boolean clockwise = true;
    private Direction bugLastMoveDir = null;
    
    // Safety for loops and stuck blobs
    private boolean[] bugVisited = new boolean[3601]; 
    private int stuckTurns = 0; // NEW: Counts turns we failed to move
    private MapLocation lastLoc = null; // NEW: To track if we actually moved

    private static final int M_LINE_TOLERANCE = 1;

    // ------------------------------------------------------------------------
    // MOVEMENT METHOD
    // ------------------------------------------------------------------------
    public void moveToTarget(MapLocation target) throws GameActionException {
        if (this.currentLocation.equals(target)){ 
            if(rc.canTurn()){
                dir = dir.rotateRight();
                rc.turn(dir);
            }
            return;
        }

        // 1. STUCK DETECTION (Anti-Blob Logic)
        if (lastLoc != null && lastLoc.equals(this.currentLocation)) {
            stuckTurns++;
        } else {
            stuckTurns = 0;
            lastLoc = this.currentLocation;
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

        int distToTarget = this.currentLocation.distanceSquaredTo(target);
        Direction dirToTarget = this.currentLocation.directionTo(target);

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
            MapLocation nextStep = this.currentLocation.add(dirToTarget);
            if (isHardBlocked(nextStep)) {
                // True wall → bug
                startBugging(target);
                followWall();
            } else {
                // Not a wall → robot congestion or free
                if (!tryMove(dirToTarget)) {
                    // IMPORTANT: DO NOT BUG
                    // Just turn or wait
                    if(rc.canTurn(dirToTarget))
                        rc.turn(dirToTarget);
                }
            }
            return;
        }


        // 5. BUGGING MODE
        
        // Loop Check
        if (this.currentLocation.equals(bugStartLocation) && stuckTurns == 0) {
            clockwise = !clockwise; // Flip direction
            java.util.Arrays.fill(bugVisited, false); 
        }

        // Exit Condition (M-Line)
        MapLocation nextDirect = this.currentLocation.add(dirToTarget);
        if (distToTarget < bugStartDistSq && isPassable(nextDirect)) {
            if (isOnMLine(this.currentLocation, bugStartLocation, target)) {
                // Try to exit. Use tryMove to avoid getting blocked by a single friend.
                if (tryMove(dirToTarget)) {
                    isBugging = false;
                } else {
                    if(rc.canTurn(dirToTarget))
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
            MapLocation loc = this.currentLocation.add(tryDir);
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
            MapLocation next = this.currentLocation.add(bestDir);
            if (!isHardBlocked(next)) {
                if (moveAndUpdate(bestDir)) {
                    bugLastMoveDir = bestDir;
                } else {
                    // Robot in the way → WAIT, do not rotate bug direction
                    if(rc.canTurn(bestDir))
                        rc.turn(bestDir);
                }
            }
            // 2. If blocked by friend, try slightly wider (offset 1)
            // This creates a "double lane" around the wall
            else {
                Direction wideDir = clockwise ? bestDir.rotateLeft() : bestDir.rotateRight();
                if (rc.canMove(wideDir) && isPassable(this.currentLocation.add(wideDir))) {
                    moveAndUpdate(wideDir);
                    // Do NOT update bugLastMoveDir to this wide dir, 
                    // or we might lose the wall reference. Keep the "ideal" one.
                    bugLastMoveDir = bestDir; 
                } else {
                    // 3. Completely blocked. Wait.
                    if(rc.canTurn(bestDir))
                        rc.turn(bestDir);
                }
            }
        }
    }

    // NEW: Tries center, then left/right. Returns true if moved.
    private boolean tryMove(Direction d) throws GameActionException {
        if (moveAndUpdate(d)) {
            return true;
        }
        if (moveAndUpdate(d.rotateLeft())) {
            return true;
        }
        if (moveAndUpdate(d.rotateLeft())) {
            return true;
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
        bugStartLocation = this.currentLocation;
        bugStartDistSq = this.currentLocation.distanceSquaredTo(target);
        bugLastMoveDir = this.currentLocation.directionTo(target);
        clockwise = true; 
        int idx = Utils.idx(this.currentLocation.x, this.currentLocation.y, mapHeight);
        if(idx >= 0 && idx < bugVisited.length) bugVisited[idx] = true;
    }

    public boolean moveAndUpdate(Direction d) throws GameActionException {
        MapLocation e = this.currentLocation.add(d);
        if(!Utils.inBounds(e.x, e.y, mapHeight, mapWidth)) return false;
        int idx = Utils.idx(e.x, e.y, mapHeight);
        if(!(canBreakDirt && tileState[idx] == Constants.tileStates.DIRT) && !rc.canMove(d)){ 
            return false;
        }else if(canBreakDirt && tileState[idx] == Constants.tileStates.DIRT){
            if(rc.canRemoveDirt(e)){
                if(!rc.isMovementReady()) return false;
                rc.removeDirt(e);
            }else{
                return false;
            }
        }
        rc.move(d);
        if(cheeseDistSq != -1){
            cheeseDistSq = cheeseDistSq + 2*(d.dx*(this.currentLocation.x-cheeseTarget.x) + d.dy*(this.currentLocation.y-cheeseTarget.y)) + d.dx*d.dx + d.dy*d.dy;
        }
        this.currentLocation = this.currentLocation.add(d);
        this.dir = d;
        // rc.turn(d); // Optional depending on bytecode
        
        if (isBugging) {
            idx = Utils.idx(this.currentLocation.x, this.currentLocation.y, mapHeight);
            if(idx >= 0 && idx < bugVisited.length) bugVisited[idx] = true;
        }
        return true;
    }

    private boolean isPassable(MapLocation loc) {
        if (!Utils.inBounds(loc.x, loc.y, mapHeight, mapWidth)) return false;
        int idx = Utils.idx(loc.x, loc.y, mapHeight);
        return tileState[idx] != Constants.tileStates.WALL;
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
        return (tileState[idx] == Constants.tileStates.WALL || (tileState[idx] == Constants.tileStates.DIRT && !canBreakDirt));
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

    public MapLocation nearestKing(){
        int nearestD = -1;
        MapLocation e = null;
        for(int i = 0; i < 5; i++){
            int x = ourRatKing[i].x;
            int y = ourRatKing[i].y;
            if(x != 0 && y!=0){
                int dist = currentLocation.distanceSquaredTo(ourRatKing[i]);
                if(nearestD == -1 || dist < nearestD){
                    e = ourRatKing[i];
                    nearestD = dist;
                }
            }else{
                break;
            }
        }

        return e;
    }

    public void attemptRatKing() throws GameActionException{
        if(rc.getRoundNum() <Constants.SPAWN_NEWKING) return;
        if(rc.getAllCheese() < Constants.RAT_KING_SPAWN_CHEESE) return;
        if(rc.canBecomeRatKing()){
            rc.becomeRatKing();
        }
    }
}
