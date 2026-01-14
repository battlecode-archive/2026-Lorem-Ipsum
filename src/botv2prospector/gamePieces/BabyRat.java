package botv2prospector.gamePieces;


import battlecode.common.Direction;
import battlecode.common.GameActionException;
import battlecode.common.MapLocation;
import battlecode.common.RobotInfo;
import battlecode.common.UnitType;
import botv2prospector.utils.Constants;
import botv2prospector.utils.Log;
import botv2prospector.utils.ReportInfo;
import botv2prospector.utils.Utils;
import botv2prospector.utils.ReportInfo.DecodedObject;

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
    MapLocation targLoc;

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
                            setTarget();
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
                            ratKingsid[ratKingI] = a.id;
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

    public void setTarget() {
        if (mineI != 0) {
            int dsq = -1;
            for (int i = 0; i < mineI; i++) {
                int newDsq = currentLocation.distanceSquaredTo(mines[i]);
                if (dsq == -1 || newDsq < dsq) {
                    targLoc = mines[i];
                    dsq = newDsq;
                }
            }
        } else {
            int side = rng.nextInt(4); // 0=left,1=right,2=bottom,3=top

            switch (side) {
                case 0: // left
                    targLoc = new MapLocation(
                            rng.nextInt(Constants.SCOUT_BORDER_DIST),
                            rng.nextInt(mapHeight));
                    break;
                case 1: // right
                    targLoc = new MapLocation(
                            mapWidth - 1 - rng.nextInt(Constants.SCOUT_BORDER_DIST),
                            rng.nextInt(mapHeight));
                    break;
                case 2: // bottom
                    targLoc = new MapLocation(
                            rng.nextInt(mapWidth),
                            rng.nextInt(Constants.SCOUT_BORDER_DIST));
                    break;
                default: // top
                    targLoc = new MapLocation(
                            rng.nextInt(mapWidth),
                            mapHeight - 1 - rng.nextInt(Constants.SCOUT_BORDER_DIST));
                    break;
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
        }else{
            if(manageRatnapping(info)) return;
            if(rc.canAttack(loc)){
                rc.attack(loc);
            }
        }
    
    }
// ------------------------------------------------------------------------
    // RATNAPPING LOGIC
    // ------------------------------------------------------------------------

    public boolean manageRatnapping(RobotInfo bot) throws GameActionException {
        // 1. If we are already carrying, we MUST handle the throw (or drop).
        // We return true so the bot doesn't try to attack while holding.
        if (rc.getCarrying() != null) {
            handleThrowing();
            return true; 
        }

        // 2. If not carrying, check if we should pick up this specific bot.
        if (bot != null) {
            return checkForRatnapTargets(bot);
        }
        
        return false;
    }

    private boolean checkForRatnapTargets(RobotInfo bot) throws GameActionException {
        if (!rc.isActionReady()) return false;
        
        // Basic Validation
        if (bot.getType() != UnitType.BABY_RAT) return false;
        if (!rc.canCarryRat(bot.location)) return false;

        boolean shouldGrab = false;

        // -- DECISION LOGIC --
        if (bot.team == rc.getTeam()) {
            // Ally: Rescue only if very low HP and we are safe
            if (bot.health < 20 && rc.getHealth() > 50) {
                shouldGrab = true;
            }
        } else {
            // Enemy: Grab if HP advantage OR Stealth
            if (bot.health < rc.getHealth() || isTargetFacingAway(bot)) {
                
                // *** OPTIMIZATION HERE ***
                // Only grab if we have a valid target to throw them at nearby.
                // Biting deals 10 damage. Throwing deals >10 damage ONLY if:
                // 1. Hits a Cat (Instant Kill)
                // 2. Hits an object within 4 tiles (Collision Dmg >= 16)
                if (hasGoodThrowTarget()) {
                    shouldGrab = true;
                }
            }
        }

        if (shouldGrab) {
            rc.carryRat(bot.location);
            return true; // We performed an action (Pickup), prevent Attacking this turn
        }
        return false; // Fall through to Attack logic
    }

    /**
     * Checks if there is a Cat, Enemy King, or Hard Obstacle nearby to throw at.
     */
    private boolean hasGoodThrowTarget() throws GameActionException {
        // 1. CATS (Instant Kill) - Range ~8 (Max throw distance)
        for (int i = 0; i < catI; i++) {
             if (currentLocation.distanceSquaredTo(catLoc[i]) <= 64) return true;
        }

        // 2. ENEMY KINGS (Disruption) - Range ~8
        for (int i = 0; i < ratKingI; i++) {
             MapLocation king = ratKingLoc[i];
             
             // Filter out our own kings (ensure we don't throw at allies)
             boolean isOurs = false;
             for(MapLocation our : ourRatKing) {
                 if (our != null && our.equals(king)) { isOurs = true; break; }
             }
             
             if (!isOurs && currentLocation.distanceSquaredTo(king) <= 64) {
                 return true;
             }
        }

        // 3. OBSTACLES (Damage Efficiency)
        // Throw damage formula: Dmg = 8 * (4 - ceil(dist/2)).
        // We need Dmg > 10 (standard bite).
        // Distance 4 -> ceil(2) -> 8*(2) = 16 dmg. (Worth it)
        // Distance 5 -> ceil(3) -> 8*(1) = 8 dmg.  (Not worth it, just bite)
        // So obstacles must be within 4 tiles.
        
        for (Direction d : Constants.directions) {
            if (d == Direction.CENTER) continue;
            
            MapLocation check = currentLocation;
            for (int k = 1; k <= 4; k++) { 
                check = check.add(d);
                
                // Check Map Bounds (Edge acts as a wall)
                if (!Utils.inBounds(check.x, check.y, mapHeight, mapWidth)) return true;
                
                // Check Walls (Memory)
                int idx = Utils.idx(check.x, check.y, mapHeight);
                if (tileState[idx] == Constants.tileStates.WALL) return true;

                // Check Robots (if visible)
                if (rc.canSenseLocation(check)) {
                    if (rc.senseRobotAtLocation(check) != null) return true;
                }
            }
        }
        
        return false;
    }

    private void handleThrowing() throws GameActionException {
        if (!rc.isActionReady()) return;

        // 1. Target Cats
        for (int i = 0; i < catI; i++) {
            if (tryTurnAndThrowAt(catLoc[i])) return;
        }

        // 2. Target Enemy Kings
        for (int i = 0; i < ratKingI; i++) {
             if (tryTurnAndThrowAt(ratKingLoc[i])) return;
        }

        // 3. Target Obstacles (Max Damage)
        Direction bestDir = null;
        int bestScore = -1;

        for (Direction d : Constants.directions) {
            if (d == Direction.CENTER) continue;
            
            int score = 0;
            MapLocation landing = currentLocation;
            
            for (int step = 1; step <= 8; step++) {
                landing = landing.add(d);

                // Check collisions (Bounds, Vision, Walls)
                boolean isBlocked = false;
                
                if (!Utils.inBounds(landing.x, landing.y, mapHeight, mapWidth)) isBlocked = true;
                else if (!rc.canSenseLocation(landing) || rc.senseRobotAtLocation(landing) != null) isBlocked = true;
                else if (tileState[Utils.idx(landing.x, landing.y, mapHeight)] == Constants.tileStates.WALL) isBlocked = true;

                if (isBlocked) {
                    score += 50; // Hit!
                    // Bonus points if hit is early (more damage)
                    if (step <= 4) score += 20; 
                    break;
                }
                score += 2; // Distance bonus
            }

            if (score > bestScore) {
                bestScore = score;
                bestDir = d;
            }
        }

        if (bestDir != null) {
            if (rc.getDirection() != bestDir) {
                if (rc.canTurn(bestDir)) rc.turn(bestDir);
                else return;
            }
            if (rc.canThrowRat()) rc.throwRat();
        }
    }

    private boolean tryTurnAndThrowAt(MapLocation target) throws GameActionException {
        if (currentLocation.distanceSquaredTo(target) > 64) return false;
        Direction toTarget = currentLocation.directionTo(target);
        if (toTarget == Direction.CENTER) return false;

        if (rc.getDirection() != toTarget) {
            if (rc.canTurn(toTarget)) rc.turn(toTarget);
            else return false;
        }

        if (rc.canThrowRat()) {
            rc.throwRat();
            return true;
        }
        return false;
    }

    // Helper for Stealth checks
    private boolean isTargetFacingAway(RobotInfo targetBot) {
        Direction theirFacing = targetBot.direction;
        Direction directionToMe = targetBot.location.directionTo(rc.getLocation());
        boolean canSeeMe = (directionToMe == theirFacing) ||
                           (directionToMe == theirFacing.rotateLeft()) ||
                           (directionToMe == theirFacing.rotateRight());
        return !canSeeMe;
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
    
    // NEW: Tracks the specific target we are bugging towards
    private MapLocation bugTarget = null;
    // NEW: Tracks how many turns we've been blocked
    private int stuckCount = 0;

    public void moveToTarget(MapLocation target) throws GameActionException {
        if (!rc.isMovementReady()) return;
        
        currentLocation = rc.getLocation();
        if (currentLocation.equals(target)){
            dir = dir.rotateRight();
            if(dir == Direction.CENTER){
                dir = Direction.NORTH;
            }
            if(rc.canTurn())
                rc.turn(dir);
        }

        // FIX #1: RESET IF TARGET CHANGED
        // If we have a new target, the old bug logic is invalid. 
        // Reset to try greedy pathing first.
        if (bugTarget == null || !bugTarget.equals(target)) {
            bugging = false;
            bugTarget = target;
            stuckCount = 0;
        }

        Direction toTarget = currentLocation.directionTo(target);
        int currDist = currentLocation.distanceSquaredTo(target);

        // =======================
        // DIRECT MODE
        // =======================
        if (!bugging) {
            if (tryMoveExact(toTarget)) {
                stuckCount = 0; // We moved, reset stuck
                return;
            }

            // Enter bug mode
            bugging = true;
            bugStartLoc = currentLocation;
            bestBugDist = currDist;
            bugClockwise = rng.nextBoolean(); // Randomize to help prevent clumping

            dir = toTarget;
            bugWallDir = bugClockwise
                    ? toTarget.rotateLeft()
                    : toTarget.rotateRight();

            bugStartWallDir = bugWallDir;
            bugLoopCooldown = 3; 
        }

        // =======================
        // BUG MODE — OPTIMISTIC EXIT
        // =======================
        if (bugLoopCooldown > 0) {
            bugLoopCooldown--;
        } else if (currentLocation.equals(bugStartLoc) && bugWallDir == bugStartWallDir) {
            // Completed full loop → flip side
            bugClockwise = !bugClockwise;
            bestBugDist = currentLocation.distanceSquaredTo(target);
            bugStartLoc = currentLocation;
            bugStartWallDir = bugWallDir;
            bugLoopCooldown = 3;
        }

        Direction greedy = currentLocation.directionTo(target);
        int greedyDist = currentLocation.add(greedy).distanceSquaredTo(target);

        // Allow regression ONLY while wall-following
        if (canEnter(greedy) && greedyDist <= bestBugDist) {
            moveOrDig(greedy);
            bugging = false;
            stuckCount = 0; // We moved, reset stuck
            return;
        }

        // =======================
        // WALL FOLLOW
        // =======================
        boolean moved = followWall(target);

        // FIX #2: HANDLE STUCK BOTS
        if (!moved) {
            stuckCount++;
            // If we haven't moved for > 2 turns, give up on this bug path.
            // This allows the bot to re-evaluate or try the other rotation next turn.
            if (stuckCount > 2) {
                bugging = false;
                stuckCount = 0;
            }
        } else {
            stuckCount = 0;
        }
    }

    // Changed return type to boolean to indicate if we successfully moved/dug
    private boolean followWall(MapLocation target) throws GameActionException {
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

            // If we dug or moved, we return true
            return true;
        }
        
        // No valid moves found (blocked by walls or friendly units)
        return false;
    }



    public boolean canEnter(Direction d) throws GameActionException {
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
