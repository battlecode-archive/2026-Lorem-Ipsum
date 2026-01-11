package botv1fighter3RUSH.gamePieces;


import battlecode.common.Direction;
import battlecode.common.GameActionException;
import battlecode.common.MapLocation;
import battlecode.common.RobotInfo;
import battlecode.common.UnitType;
import botv1fighter3RUSH.utils.Constants;
import botv1fighter3RUSH.utils.Log;
import botv1fighter3RUSH.utils.ReportInfo;
import botv1fighter3RUSH.utils.ReportInfo.DecodedObject;
import botv1fighter3RUSH.utils.Utils;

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
    public void attemptAttack(RobotInfo info) throws GameActionException{
        if(info == null) return;
        int cheese = Utils.calculateCheeseNeeded(info.health);
        
        MapLocation loc = null;
        switch(info.getType()){
            case UnitType.RAT_KING:
                loc = Utils.closestCell3x3(info.location, rc.getLocation());
                break;
            case UnitType.CAT:
                loc = Utils.closestCell2x2(info.location, rc.getLocation());
                break;
            case UnitType.BABY_RAT:
                loc = info.location;
                break;
            default:
                return;
        }
        Log.info("Attacking at position " + loc.x + " " + loc.y);
        if(cheese <= Constants.MAX_CHEESE_PER_ATTACK){
            if(rc.canAttack(loc,cheese)){
                rc.attack(loc,cheese);
            }
        }else if(rc.canAttack(loc)){
            rc.attack(loc);
        }else{
            Log.info("At: " + rc.getLocation().x + " " + rc.getLocation().y);
        }
    
    }



// ------------------------------------------------------------------------
    // BUG NAVIGATION VARIABLES
    // ------------------------------------------------------------------------
    private boolean bugging = false;
    private Direction bugWallDir;
    private boolean bugClockwise;
    private int bestBugDist = Integer.MAX_VALUE;
    private MapLocation bugStartLoc;
    private Direction bugStartWallDir;
    private int bugLoopCooldown = 0;


    public void moveToTarget(MapLocation target) throws GameActionException {
        currentLocation = rc.getLocation();
        if (currentLocation.equals(target)) return;

        Direction toTarget = currentLocation.directionTo(target);
        int currDist = currentLocation.distanceSquaredTo(target);

        // =======================
        // DIRECT MODE
        // =======================
        if (!bugging) {
            if (tryMoveExact(toTarget)) return;

            // Enter bug mode
            bugging = true;
            bugStartLoc = currentLocation;
            bestBugDist = currDist;
            bugClockwise = rng.nextBoolean();

            dir = toTarget;
            bugWallDir = bugClockwise
                    ? toTarget.rotateLeft()
                    : toTarget.rotateRight();

            // Save loop signature
            bugStartWallDir = bugWallDir;
            bugLoopCooldown = 6; // prevents immediate flip
        }

        // =======================
        // BUG MODE — OPTIMISTIC EXIT
        // =======================
        if (bugLoopCooldown > 0) {
            bugLoopCooldown--;
        } else if (currentLocation.equals(bugStartLoc)
                && bugWallDir == bugStartWallDir) {

            // Completed full loop → flip side
            bugClockwise = !bugClockwise;
            bestBugDist = currentLocation.distanceSquaredTo(target);

            // Reset loop signature
            bugStartLoc = currentLocation;
            bugStartWallDir = bugWallDir;
            bugLoopCooldown = 6;
        }

        Direction greedy = currentLocation.directionTo(target);
        MapLocation greedyNext = currentLocation.add(greedy);

        int greedyDist = greedyNext.distanceSquaredTo(target);

        // Allow regression ONLY while wall-following
        if (canEnter(greedy) && greedyDist <= bestBugDist) {
            moveOrDig(greedy);
            bugging = false;
            return;
        }

        // =======================
        // WALL FOLLOW
        // =======================
        followWall(target);
    }

    private void followWall(MapLocation target) throws GameActionException {
    Direction[] scanOrder = bugClockwise
            ? new Direction[] {
                bugWallDir.rotateRight(),
                bugWallDir.rotateRight().rotateRight(),
                bugWallDir,
                bugWallDir.rotateLeft(),
                bugWallDir.rotateLeft().rotateLeft(),
                bugWallDir.rotateLeft().rotateLeft().rotateLeft(),
                bugWallDir.rotateRight().rotateRight().rotateRight(),
                bugWallDir.rotateRight().rotateRight().rotateRight().rotateRight()
            }
            : new Direction[] {
                bugWallDir.rotateLeft(),
                bugWallDir.rotateLeft().rotateLeft(),
                bugWallDir,
                bugWallDir.rotateRight(),
                bugWallDir.rotateRight().rotateRight(),
                bugWallDir.rotateRight().rotateRight().rotateRight(),
                bugWallDir.rotateLeft().rotateLeft().rotateLeft(),
                bugWallDir.rotateLeft().rotateLeft().rotateLeft().rotateLeft()
            };

    for (Direction d : scanOrder) {
        if (!canEnter(d)) continue;

        // Perform move or dig
        boolean moved = moveOrDig(d);

        // -------------------------------
        // IMPORTANT PART — HERE
        // -------------------------------
        if (moved && !rc.getLocation().equals(currentLocation)) {
            // This case should not happen if moveOrDig updates correctly,
            // but kept for safety
            currentLocation = rc.getLocation();
        }

        if (moved && currentLocation.equals(rc.getLocation())) {
            // We MOVED (not dug)

            // Track best distance during bug
            bestBugDist = Math.min(
                bestBugDist,
                currentLocation.distanceSquaredTo(target)
            );

            // Face movement direction
            dir = d;

            // Maintain wall reference
            bugWallDir = bugClockwise
                    ? d.rotateLeft()
                    : d.rotateRight();
        }

        // If we dug, we end turn immediately
        return;
    }
}



    private boolean canEnter(Direction d) throws GameActionException {
        MapLocation next = currentLocation.add(d);

        if (!Utils.inBounds(next.x, next.y, mapHeight, mapWidth)) return false;

        int idx = Utils.idx(next.x, next.y, mapHeight);

        // Hard wall
        if (tileState[idx] == Constants.tileStates.WALL) return false;

        // Dirt handling
        if (tileState[idx] == Constants.tileStates.DIRT) {
            if (!canBreakDirt) return false;
            return rc.canRemoveDirt(next) && rc.isMovementReady();
        }

        // Normal tile
        return rc.canMove(d);
    }
    public boolean moveOrDig(Direction d) throws GameActionException {
        MapLocation next = currentLocation.add(d);
        int idx = Utils.idx(next.x, next.y, mapHeight);

        if (!canEnter(d)) return false;

        // Dig first if needed
        if (tileState[idx] == Constants.tileStates.DIRT && rc.canRemoveDirt(next)) {
            rc.removeDirt(next);
            return true; // consumes action
        }

        // Otherwise move
        rc.move(d);
        currentLocation = next;
        dir = d;
        return true;
    }


    private boolean tryMoveExact(Direction d) throws GameActionException {
        if (!canEnter(d)) return false;
        return moveOrDig(d);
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

    /**
     * Checks if the tile in a given direction is immediately passable.
     * 
     * @param loc   Current location of the bot
     * @param dir   Direction the bot wants to move
     * @return      true if the tile is free or diggable; false if blocked
     */
    public boolean canGoStraight(MapLocation loc, Direction dir) {
        MapLocation next = loc.add(dir);

        // Out of bounds
        if (!Utils.inBounds(next.x, next.y, mapHeight, mapWidth)) return false;

        int idx = Utils.idx(next.x, next.y, mapHeight);

        switch(tileState[idx]) {
            case Constants.tileStates.WALL:
                return false; // Can't move through a wall
            case Constants.tileStates.DIRT:
                return canBreakDirt && rc.canRemoveDirt(next); // Only true if we can break it
            default:
                return rc.canMove(dir); // Normal tile, check for robots or other obstacles
        }
    }

}
