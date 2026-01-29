package botv4unknown.gamePieces;

import battlecode.common.Direction;
import battlecode.common.GameActionException;
import battlecode.common.MapLocation;
import botv0survivor.utils.ReportInfo;
import botv4unknown.utils.Constants;
import botv4unknown.utils.Utils;

public class BabyRat extends GamePiece {
    public int rSTATE = Constants.BABY_STATES.SCOUT;

    int cheeseDistSq = -1;
    MapLocation cheeseTarget;
    boolean canBreakDirt;

    public BabyRat(battlecode.common.RobotController rc, boolean cb) throws GameActionException{
        super(rc,false);
        this.canBreakDirt = cb;
    }

    // ------------------------------------------------------------------------
// NAVIGATION VARIABLES
// ------------------------------------------------------------------------
private boolean bugging = false;
private Direction bugWallDir;         // The direction of the wall we are hugging relative to us
private boolean bugClockwise = true;  // Chirality of wall following
private int bestBugDist = Integer.MAX_VALUE; // Closest distance to target achieved so far
private MapLocation bugStartLoc;      // Where we started bugging (for loop detection)
private Direction bugStartWallDir;    // Wall dir when we started (for loop detection)
private int bugLoopCooldown = 0;      // Cooldown to prevent rapid chirality flipping
private MapLocation bugTarget = null; // The cached target location
private int stuckCount = 0;           // Failsafe for stuck units

// ------------------------------------------------------------------------
// MOVEMENT CONTROLLER
// ------------------------------------------------------------------------
public void moveToTarget(MapLocation target) throws GameActionException {
    if (!rc.isMovementReady()) return;
    currentLocation = rc.getLocation();

    // 1. ARRIVAL LOGIC
    if (currentLocation.equals(target)) {
        // Optional: Face center if idle at target
        Direction toCenter = currentLocation.directionTo(new MapLocation(mapWidth / 2, mapHeight / 2));
        if (dir != toCenter && rc.canTurn(toCenter)) rc.turn(toCenter);
        return;
    }

    // 2. TARGET UPDATE LOGIC ("Sticky" Target)
    // We only reset the bugging state if the target moves SIGNIFICANTLY (distSq > 2).
    // If it moves 1-2 tiles (normal unit movement), we update the coord but keep bugging.
    boolean targetChanged = (bugTarget == null) || !bugTarget.equals(target);
    boolean majorChange = (bugTarget == null) || bugTarget.distanceSquaredTo(target) > Constants.KING_MOVEMENT_TOLERANCE;

    if (majorChange) {
        // Full Reset
        bugging = false;
        bugTarget = target;
        stuckCount = 0;
        bestBugDist = Integer.MAX_VALUE;
    } else if (targetChanged) {
        // Minor update: Keep bugging, just update coordinate
        bugTarget = target;
        // Optimization: If target moved closer to us, update bestBugDist to reflect new reality
        // This prevents us from circling a wall unnecessarily if the target walked up to it.
        int currDist = currentLocation.distanceSquaredTo(target);
        if (currDist < bestBugDist) bestBugDist = currDist;
    }

    int currDist = currentLocation.distanceSquaredTo(target);
    Direction toTarget = currentLocation.directionTo(target);

    // =======================
    // NON-BUGGING STATE (Greedy)
    // =======================
    if (!bugging) {
        // Try Direct and Diagonal paths
        // We prefer the direct direction, then the diagonals.
        Direction[] tryDirs = { toTarget, toTarget.rotateLeft(), toTarget.rotateRight() };

        for (Direction d : tryDirs) {
            if (canEnter(d)) {
                // Only move if it actually makes us closer
                if (currentLocation.add(d).distanceSquaredTo(target) < currDist) {
                    if (moveOrDig(d)) {
                        stuckCount = 0;
                        return;
                    }
                }
            }
        }

        // If we are here, we are blocked. Initialize Bug Mode.
        bugging = true;
        bugStartLoc = currentLocation;
        bestBugDist = currDist;
        
        // Randomize initial direction slightly to prevent all units from clustering same side
        bugClockwise = rng.nextBoolean(); 
        
        // Initial wall direction is usually orthogonal to target direction
        bugWallDir = bugClockwise ? toTarget.rotateLeft() : toTarget.rotateRight();
        bugStartWallDir = bugWallDir;
        bugLoopCooldown = 3; 
        
        // Face the wall to start trace? Optional, but often helps.
        if (rc.canTurn(toTarget)) rc.turn(toTarget);
    }

    // =======================
    // BUGGING STATE
    // =======================
    
    // LOOP DETECTION
    // If we return to where we started bugging with the same wall reference, we are stuck in a loop.
    if (bugLoopCooldown > 0) {
        bugLoopCooldown--;
    } else if (currentLocation.equals(bugStartLoc) && bugWallDir == bugStartWallDir) {
        // Flip chirality and reset loop cooldown
        bugClockwise = !bugClockwise;
        bestBugDist = currDist; 
        bugStartLoc = currentLocation;
        bugStartWallDir = bugWallDir; // We will have a new wallDir after moving, but reset for now
        bugLoopCooldown = 5;
    }

    // BREAKOUT CHECK
    // Look for ANY valid neighbor that is closer to target than our bestBugDist.
    // We check diagonals too, as they might provide the squeeze needed to escape.
    Direction greedy = currentLocation.directionTo(target);
    Direction[] breakoutDirs = { greedy, greedy.rotateLeft(), greedy.rotateRight(), greedy.rotateLeft().rotateLeft(), greedy.rotateRight().rotateRight() };
    
    for (Direction d : breakoutDirs) {
        if (canEnter(d)) {
            int potentialDist = currentLocation.add(d).distanceSquaredTo(target);
            // Strict inequality ensures we only leave the wall if we are strictly making progress
            if (potentialDist < bestBugDist) {
                if (moveOrDig(d)) {
                    // Success! We found a path closer than the wall required.
                    bugging = false;
                    stuckCount = 0;
                    return;
                }
            }
        }
    }

    // FOLLOW WALL
    // If we can't break out, hug the wall.
    boolean moved = followWall(target);

    if (!moved) {
        stuckCount++;
        // If we can't move for several turns, we might be wedged. Reset to force a fresh path calculation.
        if (stuckCount > 3) {
            bugging = false;
            stuckCount = 0;
            bugClockwise = !bugClockwise; // Try other way next time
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

    public void attemptRatKing(boolean goingCritical, int friends) throws GameActionException {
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
        if(numRatKings >= Constants.RAT_KINGS) return;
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
        }else if(!goingCritical && friends >= 7){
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
            if(isSpace && rc.getGlobalCheese() >50){//Make sure not to go into critical and freeze if starvation
                ReportInfo e = new ReportInfo();
                e.loc = currentLocation;
                e.type = 5;
                rc.squeak(e.encode());
                rSTATE = Constants.BABY_STATES.CRITICAL;
            }
        }
        if (rc.canBecomeRatKing()) {
            rc.becomeRatKing();
        }
    }
}
