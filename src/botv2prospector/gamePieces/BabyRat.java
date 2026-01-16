package botv2prospector.gamePieces;



import battlecode.common.Clock;
import battlecode.common.Direction;
import battlecode.common.GameActionException;
import battlecode.common.MapLocation;
import battlecode.common.RobotInfo;
import battlecode.common.UnitType;
import botv2prospector.utils.Constants;
import botv2prospector.utils.Log;
import botv2prospector.utils.Utils;

public class BabyRat extends GamePiece {
    public int rSTATE = Constants.BABY_STATES.SCOUT;

    int cheeseDistSq = -1;
    MapLocation cheeseTarget;
    boolean canBreakDirt;

    public BabyRat(battlecode.common.RobotController rc, boolean cb) throws GameActionException{
        super(rc,false);
        this.canBreakDirt = cb;
        ourRatKing = new MapLocation[6];
        initPathing();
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

    // ------------------------------------------------------------------------
    // BFS VARIABLES (Add these to class level)
    // ------------------------------------------------------------------------
    // Static arrays prevent object allocation cost every turn
    private static int[] bfsQueueX = new int[100];
    private static int[] bfsQueueY = new int[100];
    private static int[] bfsQueueDir = new int[100]; // Stores the initial direction taken to get here
    private static int[] visitedMap; // To track visited tiles efficiently
    private static int visitedRound = 0; // Optimization to avoid clearing array
    
    // BFS Config
    private static final int BFS_BYTECODE_LIMIT = 2000; // Adjust based on your budget
    private static final int BFS_DEPTH_LIMIT = 20; // How many tiles to search before giving up

    // ------------------------------------------------------------------------
    // INIT (Call this once in your run() or constructor)
    // ------------------------------------------------------------------------
    private void initPathing() {
        // Initialize visited map based on map size
        if (visitedMap == null) {
            visitedMap = new int[mapWidth * mapHeight];
        }
    }

    // ------------------------------------------------------------------------
    // UPDATED MOVE LOGIC
    // ------------------------------------------------------------------------
    public void moveToTarget(MapLocation target) throws GameActionException {
        if (!rc.isMovementReady()) return;
        
        // Ensure init is called (creates arrays if null)
        initPathing();

        currentLocation = rc.getLocation();

        // 1. ARRIVAL LOGIC
        if (currentLocation.equals(target)){
            dir = dir.rotateRight();
            if(dir == Direction.CENTER) dir = Direction.NORTH;
            if(rc.canTurn()) rc.turn(dir);
            return;
        }

        // 2. TARGET RESET LOGIC
        // If target changes, we must reset all navigation states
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
            // STEP A: Try Local BFS
            // We ONLY run BFS if we are not currently bugging.
            // This prevents BFS from overriding the wall-following logic.
            Direction bfsMove = getLocalBFSOneStep(target);
            if (bfsMove != null) {
                if (moveOrDig(bfsMove)) {
                    stuckCount = 0;
                    return;
                }
            }

            // STEP B: Try Direct Greedy (if BFS failed or too expensive)
            if (tryMoveExact(toTarget)) {
                stuckCount = 0;
                return;
            }

            // STEP C: Activate Bug Mode
            bugging = true;
            bugStartLoc = currentLocation;
            bestBugDist = currDist;
            
            // Pick a random rotation to avoid team clumping, but stick to it
            bugClockwise = rng.nextBoolean(); 
            
            if(toTarget != Direction.CENTER) dir = toTarget;
            
            // Initial wall reference
            bugWallDir = bugClockwise ? toTarget.rotateLeft() : toTarget.rotateRight();
            bugStartWallDir = bugWallDir;
            bugLoopCooldown = 3; 
        }

        // =======================
        // BUGGING STATE
        // =======================
        // 1. Check for Loop / Optimistic Reset
        if (bugLoopCooldown > 0) {
            bugLoopCooldown--;
        } else if (currentLocation.equals(bugStartLoc) && bugWallDir == bugStartWallDir) {
            // We looped around the entire obstacle and are back at start.
            // Flip direction to try the other way.
            bugClockwise = !bugClockwise;
            bestBugDist = currentLocation.distanceSquaredTo(target); // Reset progress
            bugStartLoc = currentLocation;
            bugStartWallDir = bugWallDir;
            bugLoopCooldown = 3;
        }

        Direction greedy = currentLocation.directionTo(target);
        int greedyDist = currentLocation.add(greedy).distanceSquaredTo(target);

        // 2. Try to "Break Out" of Bug Mode
        // FIX: Use STRICT inequality (<) instead of (<=). 
        // This prevents sliding along the "equidistant" arc of a curved wall and re-entering.
        if (canEnter(greedy) && greedyDist < bestBugDist) {
            moveOrDig(greedy);
            bugging = false; // Successfully escaped!
            stuckCount = 0;
            return;
        }

        // 3. Wall Follow
        boolean moved = followWall(target);

        // 4. Handle Getting Stuck
        if (!moved) {
            stuckCount++;
            // If completely stuck for > 2 turns, reset to allow BFS/Greedy to re-evaluate
            // or to pick a new random rotation.
            if (stuckCount > 2) {
                bugging = false;
                stuckCount = 0;
            }
        } else {
            stuckCount = 0;
        }
    }

    // ------------------------------------------------------------------------
    // BFS IMPLEMENTATION
    // ------------------------------------------------------------------------
    /**
     * Returns the Direction of the first step towards the target.
     * Returns null if target is unreachable within BFS_DEPTH_LIMIT.
     */
    private Direction getLocalBFSOneStep(MapLocation target) throws GameActionException {
        // Increment round counter to "clear" visited array without looping through it
        visitedRound = rc.getRoundNum(); 
        
        int head = 0;
        int tail = 0;

        // Push Start
        bfsQueueX[tail] = currentLocation.x;
        bfsQueueY[tail] = currentLocation.y;
        bfsQueueDir[tail] = -1; // -1 indicates start node
        tail++;

        // Mark start as visited
        int startIdx = Utils.idx(currentLocation.x, currentLocation.y, mapHeight);
        visitedMap[startIdx] = visitedRound;

        // Directions including diagonals if your game supports it (assuming standard 8 directions)
        Direction[] dirs = Direction.allDirections(); 

        while (head < tail) {
            // Bytecode check
            if (Clock.getBytecodesLeft() < BFS_BYTECODE_LIMIT || head >= BFS_DEPTH_LIMIT) {
                return null; // Search incomplete/too expensive
            }

            int cx = bfsQueueX[head];
            int cy = bfsQueueY[head];
            int firstDirOrdinal = bfsQueueDir[head];
            head++;

            // Check neighbors
            for (int i = 0; i < dirs.length; i++) {
                Direction d = dirs[i];
                if (d == Direction.CENTER) continue;

                int nx = cx + d.dx;
                int ny = cy + d.dy;

                // Bounds check
                if (!Utils.inBounds(nx, ny, mapHeight, mapWidth)) continue;

                int nIdx = Utils.idx(nx, ny, mapHeight);

                // Visited check (O(1) using round number)
                if (visitedMap[nIdx] == visitedRound) continue;

                // ------------------------------------------------------------
                // TILE STATE CHECKS
                // ------------------------------------------------------------
                byte state = tileState[nIdx];
                
                boolean isPassable = false;

                if (state == Constants.tileStates.PASSABLE) {
                    // Check dynamic obstacles (units)
                    // Note: rc.canMove checks unit collisions
                    MapLocation loc = new MapLocation(nx, ny);
                    if (rc.canMove(d) || !currentLocation.isAdjacentTo(loc)) {
                        // If we are not adjacent, we assume we can move there eventually
                        // (ignoring units for path calculation 2 steps away)
                        isPassable = true;
                    } else if (rc.canMove(d)) {
                         isPassable = true;
                    }
                } 
                else if (state == Constants.tileStates.DIRT) {
                    if (canBreakDirt) {
                        // Treat dirt as passable but expensive? 
                        // For simple BFS, just treat as passable.
                        isPassable = true;
                    }
                }
                
                // If it is a WALL or UNKNOWN (safer to avoid), skip
                if (!isPassable) continue;

                // ------------------------------------------------------------
                // LOGIC
                // ------------------------------------------------------------
                
                // Determine the "Root Direction" (the first move we make)
                // If firstDirOrdinal is -1, we are at start, so this direction 'd' is the first move.
                int newRootDir = (firstDirOrdinal == -1) ? d.ordinal() : firstDirOrdinal;

                // Check if target reached
                if (nx == target.x && ny == target.y) {
                    // Reached target! Return the direction that started this path.
                    return Direction.values()[newRootDir];
                }

                // Add to queue
                visitedMap[nIdx] = visitedRound;
                bfsQueueX[tail] = nx;
                bfsQueueY[tail] = ny;
                bfsQueueDir[tail] = newRootDir;
                tail++;
            }
        }
        
        return null; // Target not found in local radius
    }

    // Helper wrapper for your existing tryMoveExact logic
    private boolean tryMoveExact(Direction d) throws GameActionException {
        if(canEnter(d)) {
            return moveOrDig(d);
        }
        return false;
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
                if(d != Direction.CENTER)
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
        if(d != Direction.CENTER)
            dir = d;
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

    public void attemptRatKing() throws GameActionException {
        // 1. Basic Turn/Cooldown Checks
        if (rc.getRoundNum() < Constants.SPAWN_NEWKING) return;
        
        // 2. Count current Kings
        // Note: This API call might be rc.getTypeCount(UnitType.RAT_KING) depending on version, 
        // or you might need to track it manually if communication is limited. 
        // Assuming standard Battlecode sensing/counting:

        // 3. INCOME CHECK (The Mine Ratio)
        // Rule: We need X mines to support 1 King. 
        // If we have 1 King, we want 2 Mines before making a 2nd King.
        // If we have 2 Kings, we want 4 Mines before making a 3rd.
        // This ensures we have the "Income" to pay the 2 cheese/turn tax.
        if (mineI < (ratKingI * Constants.MINES_TO_SUPPORT_KING)) {
            return; 
        }

        // 4. WEALTH CHECK (The Scaling Buffer)
        // As we get more Kings, the risk of bankruptcy increases.
        // We increase the required bank balance for every King we already have.
        // e.g., 1st extra King needs 1000 cheese. 2nd extra needs 1800 cheese.
        int safetyBuffer = Constants.RAT_KING_MIN_BANK + (ratKingI * Constants.RAT_KING_BUFFER_PER_EXISTING);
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
