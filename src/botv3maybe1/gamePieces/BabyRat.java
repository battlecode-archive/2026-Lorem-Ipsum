package botv3maybe1.gamePieces;

import battlecode.common.Direction;
import battlecode.common.GameActionException;
import battlecode.common.MapLocation;
import botv0survivor.utils.ReportInfo;
import botv3maybe1.utils.Constants;
import botv3maybe1.utils.Utils;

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

    /*// BFS Static Arrays
    private static int[] bfsQueueX = new int[100];
    private static int[] bfsQueueY = new int[100];
    private static int[] bfsQueueDir = new int[100]; 
    private static int[] visitedMap; 
    private static int visitedRound = 0; 
    
    private static final int BFS_BYTECODE_LIMIT = 2000; 
    private static final int BFS_DEPTH_LIMIT = 20; */

    // ------------------------------------------------------------------------
    // INIT
    // ------------------------------------------------------------------------
    private void initPathing() {
        /*if (visitedMap == null) {
            visitedMap = new int[mapWidth * mapHeight];
        }*/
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
            /*Direction bfsMove = getLocalBFSOneStep(target);
            if (bfsMove != null) {
                if (moveOrDig(bfsMove)) {
                    stuckCount = 0;
                    return;
                }
            }*/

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

    /*// ------------------------------------------------------------------------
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
    }*/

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
            int cx = currentLocation.x;
            int cy = currentLocation.y;
            int openSquares = 0;

            // 1. North
            if (Utils.inBounds(cx, cy + 1, mapHeight, mapWidth) && 
                tileState[Utils.idx(cx, cy + 1, mapHeight)] == Constants.tileStates.PASSABLE) openSquares++;

            // 2. South
            if (Utils.inBounds(cx, cy - 1, mapHeight, mapWidth) && 
                tileState[Utils.idx(cx, cy - 1, mapHeight)] == Constants.tileStates.PASSABLE) openSquares++;

            // 3. East
            if (Utils.inBounds(cx + 1, cy, mapHeight, mapWidth) && 
                tileState[Utils.idx(cx + 1, cy, mapHeight)] == Constants.tileStates.PASSABLE) openSquares++;

            // 4. West
            if (Utils.inBounds(cx - 1, cy, mapHeight, mapWidth) && 
                tileState[Utils.idx(cx - 1, cy, mapHeight)] == Constants.tileStates.PASSABLE) openSquares++;

            // 5. North-East
            if (Utils.inBounds(cx + 1, cy + 1, mapHeight, mapWidth) && 
                tileState[Utils.idx(cx + 1, cy + 1, mapHeight)] == Constants.tileStates.PASSABLE) openSquares++;

            // 6. North-West
            if (Utils.inBounds(cx - 1, cy + 1, mapHeight, mapWidth) && 
                tileState[Utils.idx(cx - 1, cy + 1, mapHeight)] == Constants.tileStates.PASSABLE) openSquares++;

            // 7. South-East
            if (Utils.inBounds(cx + 1, cy - 1, mapHeight, mapWidth) && 
                tileState[Utils.idx(cx + 1, cy - 1, mapHeight)] == Constants.tileStates.PASSABLE) openSquares++;

            // 8. South-West
            if (Utils.inBounds(cx - 1, cy - 1, mapHeight, mapWidth) && 
                tileState[Utils.idx(cx - 1, cy - 1, mapHeight)] == Constants.tileStates.PASSABLE) openSquares++;

            // Check if we met the criteria
            boolean isSpace = openSquares >= 7;
            if(isSpace){
                ReportInfo e = new ReportInfo();
                e.loc = currentLocation;
                e.type = 5;
                rc.squeak(e.encode());
                //rSTATE = Constants.BABY_STATES.CRITICAL;
            }
        }
        if (numRatKings < Constants.RAT_KINGS && rc.canBecomeRatKing()) {
            rc.becomeRatKing();
        }
    }
}
