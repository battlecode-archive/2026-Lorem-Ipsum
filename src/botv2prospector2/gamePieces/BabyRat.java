package botv2prospector2.gamePieces;



import battlecode.common.Clock;
import battlecode.common.Direction;
import battlecode.common.GameActionException;
import battlecode.common.MapLocation;
import battlecode.common.RobotInfo;
import battlecode.common.UnitType;
import botv2prospector2.utils.Constants;
import botv2prospector2.utils.Log;
import botv2prospector2.utils.Utils;

public class BabyRat extends GamePiece {
    public int rSTATE = Constants.BABY_STATES.SCOUT;

    int cheeseDistSq = -1;
    MapLocation cheeseTarget;
    boolean canBreakDirt;

    public BabyRat(battlecode.common.RobotController rc, boolean cb) throws GameActionException{
        super(rc,false);
        this.canBreakDirt = cb;
        initPathing();
    }

    // ------------------------------------------------------------------------
    // Combat
    // ------------------------------------------------------------------------
    //Type: 0 = baby rat, 1 = cat, 2 = rat king
    public void attemptAttack(RobotInfo info) throws GameActionException {
        // FIX: Always handle throwing first if we are holding a rat.
        // We do this regardless of the target's HP or type.
        if (rc.getCarrying() != null) {
            handleThrowing();
            return; // Don't try to bite in the same turn we try to throw
        }

        if (info == null) return;
        
        int cheese = Utils.calculateCheeseNeeded(info.health);

        MapLocation loc = null;
        switch (info.getType()) {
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

        // Standard Combat Logic
        // Note: We removed manageRatnapping from the 'else' because 
        // carrying logic is handled at the top. 
        // Now we only use checkForRatnapTargets (the pickup logic).

        if (cheese <= Constants.MAX_CHEESE_PER_ATTACK) {
            if (rc.canAttack(loc, cheese)) {
                rc.attack(loc, cheese);
            }
        } else {
            // Only attempt to PICK UP if the enemy is strong
            if (checkForRatnapTargets(info)) return;
            
            if (rc.canAttack(loc)) {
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
    // NAVIGATION VARIABLES
    // ------------------------------------------------------------------------
    private boolean bugging = false;
    private Direction bugWallDir;
    private boolean bugClockwise;
    private int bestBugDist = Integer.MAX_VALUE;
    private MapLocation bugStartLoc;
    private Direction bugStartWallDir;
    private int bugLoopCooldown = 0;
    
    private MapLocation bugTarget = null;
    private int stuckCount = 0;

    // BFS Static Arrays
    private static int[] bfsQueueX = new int[100];
    private static int[] bfsQueueY = new int[100];
    private static int[] bfsQueueDir = new int[100]; 
    private static int[] visitedMap; 
    private static int visitedRound = 0; 
    
    private static final int BFS_BYTECODE_LIMIT = 2000; 
    private static final int BFS_DEPTH_LIMIT = 20; 

    // ------------------------------------------------------------------------
    // INIT
    // ------------------------------------------------------------------------
    private void initPathing() {
        if (visitedMap == null) {
            visitedMap = new int[mapWidth * mapHeight];
        }
    }

    // ------------------------------------------------------------------------
    // MOVEMENT CONTROLLER
    // ------------------------------------------------------------------------
    public void moveToTarget(MapLocation target) throws GameActionException {
        if (!rc.isMovementReady()) return;
        
        initPathing();
        currentLocation = rc.getLocation();

        // 1. ARRIVAL LOGIC
        if (currentLocation.equals(target)){
            Direction toCenter = currentLocation.directionTo(new MapLocation(mapWidth/2, mapHeight/2));
            if(dir != toCenter && rc.canTurn(toCenter)) rc.turn(toCenter);
            return;
        }

        // 2. TARGET RESET LOGIC
        if (bugTarget == null || !bugTarget.equals(target)) {
            bugging = false;
            bugTarget = target;
            stuckCount = 0;
            bestBugDist = Integer.MAX_VALUE;
        }

        Direction toTarget = currentLocation.directionTo(target);
        int currDist = currentLocation.distanceSquaredTo(target);

        // =======================
        // NON-BUGGING STATE
        // =======================
        if (!bugging) {
            // STEP A: Local BFS
            Direction bfsMove = getLocalBFSOneStep(target);
            if (bfsMove != null) {
                if (moveOrDig(bfsMove)) {
                    stuckCount = 0;
                    return;
                }
            }

            // STEP B: Greedy
            if (canEnter(toTarget) && moveOrDig(toTarget)) {
                stuckCount = 0;
                return;
            }

            // --- FIX START: UNIT COLLISION HANDLING ---
            // If we are blocked by a UNIT, do not start bugging yet.
            // Treating friends as walls creates infinite loops.
            if (isBlockedByUnit(toTarget)) {
                // Optional: Random jitter to let others pass or slide around
                if (rng.nextInt(100) < 20) { 
                     tryMoveRandom();
                }
                // Face the target, but return to wait for the path to clear
                if (rc.canTurn(toTarget)) rc.turn(toTarget);
                return; 
            }
            // --- FIX END ---

            // STEP C: Activate Bug Mode (Only if blocked by Wall/Dirt)
            bugging = true;
            bugStartLoc = currentLocation;
            bestBugDist = currDist;
            bugClockwise = rng.nextBoolean(); 
            
            if (rc.canTurn(toTarget)) rc.turn(toTarget); 
            
            bugWallDir = bugClockwise ? toTarget.rotateLeft() : toTarget.rotateRight();
            bugStartWallDir = bugWallDir;
            bugLoopCooldown = 3; 
        }

        // =======================
        // BUGGING STATE
        // =======================
        if (bugLoopCooldown > 0) {
            bugLoopCooldown--;
        } else if (currentLocation.equals(bugStartLoc) && bugWallDir == bugStartWallDir) {
            bugClockwise = !bugClockwise;
            bestBugDist = currentLocation.distanceSquaredTo(target); 
            bugStartLoc = currentLocation;
            bugStartWallDir = bugWallDir;
            bugLoopCooldown = 3;
        }

        Direction greedy = currentLocation.directionTo(target);
        int greedyDist = currentLocation.add(greedy).distanceSquaredTo(target);

        // Try to break out
        if (canEnter(greedy) && greedyDist < bestBugDist) {
            moveOrDig(greedy);
            bugging = false; 
            stuckCount = 0;
            return;
        }

        // Follow Wall
        boolean moved = followWall(target);

        if (!moved) {
            stuckCount++;
            // --- FIX START: DISPERSE PILE UPS ---
            if (stuckCount > 2) {
                // If we are stuck multiple turns, we are likely in a unit-clump.
                // Move randomly to break the knot.
                tryMoveRandom();
                
                bugging = false;
                stuckCount = 0;
            }
            // --- FIX END ---
        } else {
            stuckCount = 0;
        }
    }

    // ------------------------------------------------------------------------
    // SMART MOVEMENT & STRAFING
    // ------------------------------------------------------------------------
    
    /**
     * Handles the logic for moving, digging, or turning to scout.
     * Returns TRUE if an action (turn, move, dig) was consumed.
     */
    // ------------------------------------------------------------------------
    // REVISED SMART MOVEMENT (Fixes Move+Turn & Edge Stuck)
    // ------------------------------------------------------------------------
    public boolean moveOrDig(Direction moveDir) throws GameActionException {
        MapLocation next = currentLocation.add(moveDir);

        // 1. OUT OF BOUNDS / BLOCKED CHECK
        if (!canEnter(moveDir)) {
            // FIX #1: Stuck on Edge
            // Only turn to face the obstacle if it is actually INSIDE the map (wall/unit).
            // If we hit the map edge (out of bounds), do NOT turn to face it.
            if (Utils.inBounds(next.x, next.y, mapHeight, mapWidth)) {
                 if (dir != moveDir && rc.canTurn(moveDir)) {
                     rc.turn(moveDir);
                     dir = moveDir;
                     return true;
                 }
            }
            return false;
        }

        // 2. DIGGING
        int idx = Utils.idx(next.x, next.y, mapHeight);
        if (tileState[idx] == Constants.tileStates.DIRT && rc.canRemoveDirt(next)) {
            rc.removeDirt(next);
            return true;
        }

        // 3. SMART MOVE (Attempt Turn AND Move in one go)
        boolean actionTaken = false;
        Direction currentDir = dir; 
        Direction idealDir = currentDir;

        // A. Safety Turn (Blind Spot)
        // If moving backwards relative to facing, force a turn first.
        Direction opp = moveDir.opposite();
        if (currentDir == opp || currentDir == opp.rotateLeft() || currentDir == opp.rotateRight()) {
            idealDir = moveDir;
        } 
        // B. Scouting Jitter
        // Otherwise, angle slightly to see more (Scouting), but stick to moveDir mostly
        else {
            idealDir = getScoutingDirection(moveDir);
        }

        // EXECUTE TURN
        if (currentDir != idealDir && rc.canTurn(idealDir)) {
            rc.turn(idealDir);
            dir = idealDir; // Update internal state
            actionTaken = true;
            // FIX #2: Do NOT return true here. 
            // Fall through to attempt movement in the same turn.
        }

        // EXECUTE MOVE
        // Check rc.canMove again! Turning might have increased cooldown.
        // If we have enough cooldown, this will execute immediately after the turn.
        if (rc.canMove(moveDir)) {
            rc.move(moveDir);
            currentLocation = rc.getLocation(); 
            actionTaken = true;
        } 

        return actionTaken;
    }

    // ------------------------------------------------------------------------
    // REVISED WALL FOLLOWER (Handles "Turn Only" vs "Move")
    // ------------------------------------------------------------------------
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
            // Standard check: skip blocked tiles
            if (!canEnter(d)) continue;

            // Track location before moving to detect if we actually moved or just turned
            MapLocation prevLoc = currentLocation;

            // Attempt the action
            boolean actionTaken = moveOrDig(d);

            if (actionTaken) {
                // If we PHYSICALLY moved (coordinates changed), update bug state
                if (!currentLocation.equals(prevLoc)) {
                    bestBugDist = Math.min(
                        bestBugDist,
                        currentLocation.distanceSquaredTo(target)
                    );

                    // Update the wall reference based on the move direction 'd'
                    bugWallDir = bugClockwise ? d.rotateLeft() : d.rotateRight();
                }
                // If we only turned (because cooldown prevented move), we still return true.
                // We have "committed" to this direction 'd', and will move there next turn.
                return true;
            }
        }
        
        return false;
    }


    /**
     * Returns a "Target Facing Direction" based on the round number.
     * This allows the bot to sweep its vision cone left/right while moving forward.
     */
    private Direction getScoutingDirection(Direction moveDir) {
        int cycle = rc.getRoundNum() % 16; 
        
        // 50% of the time, face directly forward for speed/clarity
        if (cycle < 8) return moveDir;
        
        // 25% of the time, angle Left
        if (cycle < 12) return moveDir.rotateLeft();
        
        // 25% of the time, angle Right
        return moveDir.rotateRight();
    }

    // ------------------------------------------------------------------------
    // BFS & UTILS (Kept mostly same, added visitedRound logic)
    // ------------------------------------------------------------------------
    private Direction getLocalBFSOneStep(MapLocation target) throws GameActionException {
        visitedRound = rc.getRoundNum(); 
        int head = 0;
        int tail = 0;

        bfsQueueX[tail] = currentLocation.x;
        bfsQueueY[tail] = currentLocation.y;
        bfsQueueDir[tail] = -1;
        tail++;

        int startIdx = Utils.idx(currentLocation.x, currentLocation.y, mapHeight);
        visitedMap[startIdx] = visitedRound;

        Direction[] dirs = Direction.allDirections(); 

        while (head < tail) {
            if (Clock.getBytecodesLeft() < BFS_BYTECODE_LIMIT || head >= BFS_DEPTH_LIMIT) return null;

            int cx = bfsQueueX[head];
            int cy = bfsQueueY[head];
            int firstDirOrdinal = bfsQueueDir[head];
            head++;

            for (int i = 0; i < dirs.length; i++) {
                Direction d = dirs[i];
                if (d == Direction.CENTER) continue;

                int nx = cx + d.dx;
                int ny = cy + d.dy;
                if (!Utils.inBounds(nx, ny, mapHeight, mapWidth)) continue;

                int nIdx = Utils.idx(nx, ny, mapHeight);
                if (visitedMap[nIdx] == visitedRound) continue;

                byte state = tileState[nIdx];
                boolean isPassable = (state == Constants.tileStates.PASSABLE) || (state == Constants.tileStates.DIRT && canBreakDirt);
                
                // BFS treats units as passable for path-finding (radius > 1) 
                // but checks strict collisions for the immediate next step.
                if (state == Constants.tileStates.PASSABLE && cx == currentLocation.x && cy == currentLocation.y) {
                    if (!rc.canMove(d)) isPassable = false;
                }

                if (!isPassable) continue;

                int newRootDir = (firstDirOrdinal == -1) ? d.ordinal() : firstDirOrdinal;

                if (nx == target.x && ny == target.y) {
                    return Direction.values()[newRootDir];
                }

                visitedMap[nIdx] = visitedRound;
                bfsQueueX[tail] = nx;
                bfsQueueY[tail] = ny;
                bfsQueueDir[tail] = newRootDir;
                tail++;
            }
        }
        return null;
    }

    public boolean canEnter(Direction d) throws GameActionException {
        MapLocation next = currentLocation.add(d);
        if (!Utils.inBounds(next.x, next.y, mapHeight, mapWidth)) return false;
        int idx = Utils.idx(next.x, next.y, mapHeight);
        
        if (tileState[idx] == Constants.tileStates.WALL) return false;
        if (tileState[idx] == Constants.tileStates.DIRT) {
            if (!canBreakDirt) return false;
            return rc.canRemoveDirt(next) && rc.isMovementReady();
        }
        return rc.canMove(d);
    }
    // ------------------------------------------------------------------------
    // ANTI-CLUMPING HELPERS
    // ------------------------------------------------------------------------
    
    // Checks if a direction is blocked specifically by a Unit (Friend/Enemy)
    // rather than a Wall or Dirt.
    private boolean isBlockedByUnit(Direction d) {
        MapLocation next = currentLocation.add(d);
        if (!Utils.inBounds(next.x, next.y, mapHeight, mapWidth)) return false;
        
        int idx = Utils.idx(next.x, next.y, mapHeight);
        
        // If it's a WALL or DIRT, it's a hard obstacle, not a unit
        if (tileState[idx] == Constants.tileStates.WALL) return false;
        if (tileState[idx] == Constants.tileStates.DIRT) return false;
        
        // If map says passable, but engine says no move, it's occupied by a unit
        // (or we are in cooldown, but this assumes we checked isMovementReady)
        if (!rc.canMove(d)) return true;
        
        return false;
    }

    // Tries to move in any valid random direction to break a deadlock
    private boolean tryMoveRandom() throws GameActionException {
        Direction[] dirs = Direction.allDirections();
        // Shuffle or pick random start
        int start = rng.nextInt(dirs.length);
        for (int i = 0; i < dirs.length; i++) {
            Direction d = dirs[(start + i) % dirs.length];
            if (d == Direction.CENTER) continue;
            if (canEnter(d) && rc.canMove(d)) {
                rc.move(d);
                currentLocation = rc.getLocation();
                return true;
            }
        }
        return false;
    }

    public MapLocation nearestKing(){
        int nearestD = -1;
        MapLocation e = null;
        for(int i = 0; i < Constants.RAT_KINGS; i++){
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

    public void attemptRatKing() throws GameActionException {
        // 1. Basic Turn/Cooldown Checks
        if (rc.getRoundNum() < Constants.SPAWN_NEWKING) return;
        
        // 2. Count current Kings
        // Note: This API call might be rc.getTypeCount(UnitType.RAT_KING) depending on version, 
        // or you might need to track it manually if communication is limited. 
        // Assuming standard Battlecode sensing/counting:
        int numRatKings = 0;
        for(int i = 0; i < Constants.RAT_KINGS; i++){
            if(ourRatKing[i] != null){
                int x = ourRatKing[i].x;
                int y = ourRatKing[i].y;
                if(x != 0 && y!=0){
                    numRatKings +=1;
                }
            }
        }

        // 3. INCOME CHECK (The Mine Ratio)
        // Rule: We need X mines to support 1 King. 
        // If we have 1 King, we want 2 Mines before making a 2nd King.
        // If we have 2 Kings, we want 4 Mines before making a 3rd.
        // This ensures we have the "Income" to pay the 2 cheese/turn tax.
        if (mineI < (numRatKings * Constants.MINES_TO_SUPPORT_KING)) {
            return; 
        }

        // 4. WEALTH CHECK (The Scaling Buffer)
        // As we get more Kings, the risk of bankruptcy increases.
        // We increase the required bank balance for every King we already have.
        // e.g., 1st extra King needs 1000 cheese. 2nd extra needs 1800 cheese.
        int safetyBuffer = Constants.RAT_KING_MIN_BANK + (numRatKings * Constants.RAT_KING_BUFFER_PER_EXISTING);
        if (rc.getAllCheese() < safetyBuffer) {
            return;
        }

        // 5. POPULATION CHECK
        // Don't evolve if our army is small. We lose 7 rats to make a King.
        // If our cost is low (small army), we can't afford to sacrifice 7 units.
        if (rc.getCurrentRatCost() < Constants.RAT_KING_MIN_POP_COST) {
            return;
        }

        // 6. Execution
        if (rc.canBecomeRatKing()) {
            rc.becomeRatKing();
            // Optional: Update global array or communicate that a new King is born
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
