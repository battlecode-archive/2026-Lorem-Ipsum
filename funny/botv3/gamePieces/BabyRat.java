package botv3.gamePieces;

import org.apache.commons.io.input.buffer.CircularBufferInputStream;

import battlecode.common.Clock;
import battlecode.common.Direction;
import battlecode.common.GameActionException;
import battlecode.common.MapLocation;
import battlecode.common.RobotController;
import botv0survivor.utils.ReportInfo;
import botv3.utils.Constants;
import botv3.utils.Memory;
import botv3.utils.Utils;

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
            // STEP A: Local BFS (Keep as is)
            Direction bfsMove = getLocalBFSOneStep(target);
            if (bfsMove != null) {
                if (moveOrDig(bfsMove)) {
                    stuckCount = 0;
                    return;
                }
            }

            // STEP B: Greedy with Diagonals
            // FIX: Instead of checking only 'toTarget', check toTarget AND its immediate diagonals.
            // If the direct path is blocked, the adjacent diagonals often still reduce distance.
            Direction[] tryDirs = { toTarget, toTarget.rotateLeft(), toTarget.rotateRight() };
            
            for (Direction d : tryDirs) {
                // Check if we can enter AND if this move actually makes us closer to target
                if (canEnter(d)) {
                    int newDist = currentLocation.add(d).distanceSquaredTo(target);
                    if (newDist < currDist) {
                        if (moveOrDig(d)) {
                            stuckCount = 0;
                            return;
                        }
                    }
                }
            }

            // STEP C: Activate Bug Mode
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

        // Try to break out (FIX: Added diagonal checks here too)
        // If we find ANY opening closer than our bestBugDist, take it and stop bugging.
        Direction[] breakoutDirs = { greedy, greedy.rotateLeft(), greedy.rotateRight() };
        
        for (Direction d : breakoutDirs) {
            if (canEnter(d)) {
                int dist = currentLocation.add(d).distanceSquaredTo(target);
                if (dist < bestBugDist) {
                    if (moveOrDig(d)) {
                        bugging = false; 
                        stuckCount = 0;
                        return;
                    }
                }
            }
        }

        // Follow Wall
        boolean moved = followWall(target);

        if (!moved) {
            stuckCount++;
            if (stuckCount > 2) {
                bugging = false;
                stuckCount = 0;
            }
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
    // REVISED WALL FOLLOWER (Prioritizes Hugging/Diagonals)
    // ------------------------------------------------------------------------
    private boolean followWall(MapLocation target) throws GameActionException {
        // We reorder the scan to check the "Inward" directions first.
        // This ensures that if a diagonal opens up (like NW), we take it immediately 
        // instead of going Straight or turning Outward.
        
        Direction[] scanOrder = bugClockwise
                ? new Direction[] {
                    // CLOCKWISE (Wall on Left):
                    // 1. Check Left (Wrap around corner)
                    bugWallDir.rotateLeft(),
                    // 2. Check Straight-Left (The Diagonal Cut - e.g., NW)
                    bugWallDir,
                    // 3. Check Straight (Continue along wall)
                    bugWallDir.rotateRight(),
                    // 4. Check Straight-Right (Turn outward)
                    bugWallDir.rotateRight().rotateRight(),
                    // Remaining...
                    bugWallDir.rotateRight().rotateRight().rotateRight(),
                    bugWallDir.rotateRight().rotateRight().rotateRight().rotateRight(),
                    bugWallDir.rotateLeft().rotateLeft().rotateLeft(), // Behind
                    bugWallDir.rotateLeft().rotateLeft()               // Behind
                }
                : new Direction[] {
                    // COUNTER-CLOCKWISE (Wall on Right):
                    // 1. Check Right (Wrap around corner)
                    bugWallDir.rotateRight(),
                    // 2. Check Straight-Right (The Diagonal Cut - e.g., NE)
                    bugWallDir,
                    // 3. Check Straight
                    bugWallDir.rotateLeft(),
                    // 4. Check Straight-Left (Turn outward)
                    bugWallDir.rotateLeft().rotateLeft(),
                    // Remaining...
                    bugWallDir.rotateLeft().rotateLeft().rotateLeft(),
                    bugWallDir.rotateLeft().rotateLeft().rotateLeft().rotateLeft(),
                    bugWallDir.rotateRight().rotateRight().rotateRight(),
                    bugWallDir.rotateRight().rotateRight()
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
                    // This maintains the "Diagonal Front" reference for the next turn
                    bugWallDir = bugClockwise ? d.rotateLeft() : d.rotateRight();
                }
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

    public MapLocation nearestKing(){
        int nearestD = -1;
        MapLocation e = new MapLocation(0, 0);
        for(int i = 0; i < Constants.RAT_KINGS; i++){
            if(ourRatKing[i].alive){
                int dist = currentLocation.distanceSquaredTo(ourRatKing[i].loc);
                if(nearestD == -1 || dist < nearestD){
                    e = ourRatKing[i].loc;
                    nearestD = dist;
                }
            }
        }
        return e;
    }

    public void attemptRatKing() throws GameActionException {
        //Critical
        int numRatKings = 0;
        boolean hasCritical = false; 
        for(int i = 0; i < Constants.RAT_KINGS; i++){
            if(ourRatKing[i].alive){
                numRatKings +=1;
                if(ourRatKing[i].critical){
                    hasCritical = true;
                }
            }
        }
        if(!(hasCritical && numRatKings == 1)){
            if (rc.getRoundNum() < Constants.SPAWN_NEWKING) return;
            if (mineI < (numRatKings * Constants.MINES_TO_SUPPORT_KING)) {
                return; 
            }
            int safetyBuffer = Constants.RAT_KING_MIN_BANK + (numRatKings * Constants.RAT_KING_BUFFER_PER_EXISTING);
            if (rc.getAllCheese() < safetyBuffer) {
                return;
            }
            if (rc.getCurrentRatCost() < Constants.RAT_KING_MIN_POP_COST) {
                return;
            }
        }else{
            ReportInfo e = new ReportInfo();
            e.loc = currentLocation;
            e.type = 5;
            rc.squeak(e.encode());
        }
        if (rc.canBecomeRatKing()) {
            rc.becomeRatKing();
        }
    }

    /**
     * Container for the result.
     */
    public static class ThrowResult {
        public MapLocation standLocation; // Where you should move to (or stay)
        public Direction throwDirection;  // Where you should throw
        public int expectedScore;

        public ThrowResult(MapLocation loc, Direction dir, int score) {
            this.standLocation = loc;
            this.throwDirection = dir;
            this.expectedScore = score;
        }
    }

    /**
     * Calculates the best location to stand and direction to throw.
     * 
     * @param rc The RobotController
     * @param memories Array of memories containing unit info
     * @param tileState Global byte array of the map
     * @param currentLocation The robot's current location (The anchor for calculations)
     * @param currentRound The current round number
     * @return ThrowResult containing best spot and throw direction
     */
    public ThrowResult getBestThrowAction(Memory[] memories, int currentRound) {
        
        // 1. Build the local unit score grid
        // This grid represents the world relative to 'currentLocation'.
        // unitScoreGrid[CENTER_IDX][CENTER_IDX] is exactly where the robot is right now.
        int[][] unitScoreGrid = new int[Constants.GRID_DIM][Constants.GRID_DIM];
        boolean ratKingDetected = false;

        for (Memory mem : memories) {
            if (mem == null) continue;
            if (mem.isStale(currentRound)) continue;

            MapLocation unitLoc = mem.robotLoc;
            
            // Calculate vector from Current Location to Unit Location
            // This is where "currentLocation" is factored in!
            int dx = unitLoc.x - currentLocation.x;
            int dy = unitLoc.y - currentLocation.y;

            // Optimization: Skip units that are too far to ever hit 
            // (even if we move 5 tiles and throw 4, max range is 9)
            if (Math.abs(dx) > Constants.MAX_RADIUS_INTEREST + 2 || 
                Math.abs(dy) > Constants.MAX_RADIUS_INTEREST + 2) continue;

            int score = 0;
            int radiusOffset = 0; // 0 for 1x1, 1 for 3x3

            switch (mem.type) {
                case RAT_KING:
                    score = Constants.THROW_AT_RAT_KING;
                    radiusOffset = 1; // 3x3 (Radius ~1)
                    ratKingDetected = true;
                    break;
                case CAT:
                    score = Constants.THROW_AT_CAT;
                    // Cats are 2x2. Paint manually.
                    paintGrid(unitScoreGrid, dx, dy, 1, 1, score); 
                    continue; 
                case BABY_RAT:
                    score = mem.friend ? Constants.THROW_AT_ALLY : Constants.THROW_AT_RAT;
                    radiusOffset = 0; // 1x1
                    break;
                default:
                    continue;
            }

            // Paint square units (Kings and Rats)
            for (int ox = -radiusOffset; ox <= radiusOffset; ox++) {
                for (int oy = -radiusOffset; oy <= radiusOffset; oy++) {
                    paintGrid(unitScoreGrid, dx + ox, dy + oy, 0, 0, score);
                }
            }
        }

        // 2. Determine search space
        // If no Rat King, we only calculate throws from where we currently stand.
        int maxMove = ratKingDetected ? Constants.SEARCH_MOVE_RADIUS : 0;

        int bestScore = -99999;
        MapLocation bestLoc = currentLocation;
        Direction bestDir = Direction.CENTER;

        // 3. Iterate candidate standing positions
        // We look at offsets from our current location.
        for (int moveX = -maxMove; moveX <= maxMove; moveX++) {
            for (int moveY = -maxMove; moveY <= maxMove; moveY++) {
                
                // If not searching (maxMove is 0), skip everything except 0,0
                if (maxMove == 0 && (moveX != 0 || moveY != 0)) continue;

                // Circular distance check (Euclidean distance <= 5)
                if (moveX * moveX + moveY * moveY > Constants.SEARCH_MOVE_RADIUS * Constants.SEARCH_MOVE_RADIUS) continue;

                // Calculate the ACTUAL map location for this candidate spot
                MapLocation candidateLoc = currentLocation.translate(moveX, moveY);

                // Verify the candidate standing spot is actually PASSABLE on the global map
                // (We don't need to check 0,0 because we are already standing there)
                if (moveX != 0 || moveY != 0) {
                    if (!isPassable(candidateLoc, tileState, rc)) continue;
                }

                // 4. Raycast all 8 directions from this CANDIDATE location
                for (Direction dir : Direction.allDirections()) {
                    // We pass 'currentLocation' as the origin, because 'unitScoreGrid' is built relative to it.
                    int score = calculateSimulatedThrow(candidateLoc, dir, currentLocation, tileState, unitScoreGrid, rc);
                    
                    if (score > bestScore) {
                        bestScore = score;
                        bestLoc = candidateLoc;
                        bestDir = dir;
                    }
                }
            }
        }

        return new ThrowResult(bestLoc, bestDir, bestScore);
    }

    /**
     * Helper to safely mark the local grid.
     */
    private static void paintGrid(int[][] grid, int relX, int relY, int wOffset, int hOffset, int score) {
        for (int x = relX; x <= relX + wOffset; x++) {
            for (int y = relY; y <= relY + hOffset; y++) {
                // Convert relative coordinate to array index
                int gridX = x + Constants.CENTER_IDX;
                int gridY = y + Constants.CENTER_IDX;
                
                if (gridX >= 0 && gridX < Constants.GRID_DIM && gridY >= 0 && gridY < Constants.GRID_DIM) {
                    // Accumulate score (or max, depending on preference. Accumulate handles overlapping densities)
                    grid[gridX][gridY] = score;
                }
            }
        }
    }

    /**
     * Simulates the throw from a hypothetical location.
     * 
     * @param startLoc The location we are throwing FROM (Candidate Spot).
     * @param dir The direction we are throwing.
     * @param originLoc The robot's ACTUAL current location (The Anchor).
     * @param tileState Global map data.
     * @param unitScoreGrid Pre-computed unit scores centered on originLoc.
     */
    private static int calculateSimulatedThrow(MapLocation startLoc, Direction dir, MapLocation originLoc, byte[] tileState, int[][] unitScoreGrid, RobotController rc) {
        MapLocation currentCheck = startLoc;
        
        // Logic: Space immediately in front of thrower must be passable
        MapLocation immediateFront = startLoc.add(dir);
        if (!isPassable(immediateFront, tileState, rc)) {
            return -99999; // Cannot throw
        }

        // Raycast loop
        for (int step = 1; step <= Constants.THROW_RANGE; step++) {
            currentCheck = currentCheck.add(dir);

            // 1. Check Global Terrain (Wall/Dirt)
            // We use global map coordinates here because walls don't move.
            int tState = getTileState(currentCheck, tileState, rc);
            
            // If we hit a wall or dirt...
            if (tState == Constants.tileStates.WALL || tState == Constants.tileStates.DIRT) {
                return Constants.THROW_AT_OBSTACLE; // Return obstacle score (1)
            }
            
            if (tState == Constants.tileStates.UNKNOWN) {
                return 0; 
            }

            // 2. Check Unit Collision
            // We calculate where the ray is relative to the ANCHOR (originLoc).
            // Example: If I moved 5 North, and throw 1 North. My ray is 6 North of origin.
            int gridX = currentCheck.x - originLoc.x + Constants.CENTER_IDX;
            int gridY = currentCheck.y - originLoc.y + Constants.CENTER_IDX;

            if (gridX >= 0 && gridX < Constants.GRID_DIM && gridY >= 0 && gridY < Constants.GRID_DIM) {
                int unitScore = unitScoreGrid[gridX][gridY];
                if (unitScore != 0) {
                    // Hit a unit
                    return unitScore;
                }
            }
        }

        // Traveled full distance, hit nothing
        return 0;
    }

    private static int getTileState(MapLocation loc, byte[] tileState, RobotController rc) {
        // Assuming Utils.idx is available
        int index = Utils.idx(loc.x, loc.y, rc.getMapHeight());
        if (index < 0 || index >= tileState.length) return Constants.tileStates.UNKNOWN;
        return tileState[index];
    }

    private static boolean isPassable(MapLocation loc, byte[] tileState, RobotController rc) {
        return getTileState(loc, tileState, rc) == Constants.tileStates.PASSABLE;
    }
}
