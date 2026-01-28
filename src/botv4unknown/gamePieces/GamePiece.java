package botv4unknown.gamePieces;

import java.util.Random;

import battlecode.common.Direction;
import battlecode.common.GameActionException;
import battlecode.common.MapInfo;
import battlecode.common.MapLocation;
import battlecode.common.RobotController;
import battlecode.common.RobotInfo;
import battlecode.common.Team;
import battlecode.common.UnitType;
import botv4unknown.utils.Constants;
import botv4unknown.utils.RatKingInfo;
import botv4unknown.utils.ReportInfo;
import botv4unknown.utils.ReportInfo.DecodedObject;
import botv4unknown.utils.Utils;

public class GamePiece {
    public RobotController rc;
    public Random rng;
    public MapLocation currentLocation;
    public Direction dir;
    public int mapHeight;
    public int mapWidth;
    public Team myTeam;
    public byte[] tileState;
    public RatKingInfo[] ourRatKing;
    public MapLocation[] mines = new MapLocation[Constants.MAX_MINES];
    public int[] ratKingsid = new int[6];
    int mineI = 0;
    MapLocation targLoc;
    boolean isRatKing;
    boolean RAT_KING_SHOULD_MOVE_CHEESE = false;
    MapLocation RAT_KING_NEW_CHEESE_LOC = null;


    GamePiece(RobotController rc, boolean ratK) throws GameActionException {
        this.rc = rc;
        ourRatKing = new RatKingInfo[Constants.RAT_KINGS];
        for (int i = 0; i < Constants.RAT_KINGS; i++){
            ourRatKing[i] = new RatKingInfo();
        }
        currentLocation = rc.getLocation();
        mapHeight = rc.getMapHeight();
        mapWidth = rc.getMapWidth();
        rng = new Random(rc.getID() * mapHeight * mapWidth);
        dir = Constants.directions[rng.nextInt(Constants.directions.length)];
        myTeam = rc.getTeam();
        if(rc.canTurn(dir))
            rc.turn(dir);
        int a = rc.getMapWidth() * rc.getMapHeight();
        tileState = new byte[a];
        isRatKing = ratK;
    }

    public void tick() throws GameActionException {

    }

    public int readArray(int bitNum, int numBits) throws GameActionException {
        int result = 0;

        int startIdx = bitNum / 10;
        int endIdx = (bitNum + numBits - 1) / 10;

        int shift = 0;

        for (int i = startIdx; i <= endIdx; i++) {
            int entry = rc.readSharedArray(i);

            int lo = (i == startIdx) ? bitNum % 10 : 0;
            int hi = (i == endIdx) ? (bitNum + numBits - 1) % 10 : 9;

            int width = hi - lo + 1;
            int mask = (1 << width) - 1;

            int bits = (entry >> lo) & mask;
            result |= bits << shift;

            shift += width;
        }

        return result;
    }

    public void handleMap(MapInfo[] mapInfos, int rawCheese) throws GameActionException {
        for (MapInfo info : mapInfos) {
            MapLocation theLoc = info.getMapLocation();
            int i = Utils.idx(theLoc.x, theLoc.y, rc.getMapHeight());
            if (info.isWall()) {
                tileState[i] = Constants.tileStates.WALL;
            } else if (info.isDirt()) {
                tileState[i] = Constants.tileStates.DIRT;
            } else {
                tileState[i] = Constants.tileStates.PASSABLE;
            }
            boolean pickedUp = false;
            if ((rawCheese == -1 || rawCheese < Constants.MAX_RAW_CHEESE) && info.getCheeseAmount() > 0) {
                // collect cheese
                if (rc.canPickUpCheese(theLoc)) {
                    pickedUp = true;
                    rc.pickUpCheese(theLoc);
                }
            }
            if(isRatKing && !pickedUp && info.getCheeseAmount() > 0){
                RAT_KING_SHOULD_MOVE_CHEESE = true;
                RAT_KING_NEW_CHEESE_LOC = info.getMapLocation();
            }
        }
    }

    public static Direction escapeFromThreats(RobotController rc, RobotInfo[] enemies) throws GameActionException {
        MapLocation me = rc.getLocation();
        int dx = 0, dy = 0;

        for (RobotInfo e : enemies) {
            int w = (e.type == UnitType.CAT) ? 3 : 1; // cats are scarier
            dx += w * (me.x - e.location.x);
            dy += w * (me.y - e.location.y);
        }

        if (dx == 0 && dy == 0)
            return Direction.CENTER;

        Direction best = Direction.CENTER;
        int bestScore = -999;

        for (Direction d : Direction.values()) {
            if (!rc.canMove(d))
                continue;
            MapLocation n = me.add(d);
            int score = 0;
            for (RobotInfo e : enemies) {
                score += n.distanceSquaredTo(e.location);
            }
            if (score > bestScore) {
                bestScore = score;
                best = d;
            }
        }
        return best;
    }

    public Direction bestEscapeDir(RobotController rc, RobotInfo[] threats)
            throws GameActionException {

        MapLocation me = rc.getLocation();
        Direction best = Direction.CENTER;
        int bestScore = -1;

        for (Direction d : Direction.values()) {
            if (d == Direction.CENTER || !rc.canMove(d))
                continue;

            MapLocation n = me.add(d);
            int score = 0;

            for (RobotInfo e : threats) {
                int dist = n.distanceSquaredTo(e.location);
                int w = (e.type == UnitType.CAT) ? 4 : 1;
                score += w * dist;
            }

            if (score > bestScore) {
                bestScore = score;
                best = d;
            }
        }
        return best;
    }

    // ---------------------------------------------------------
    // STATE VARIABLES (Must be outside the function)
    // ---------------------------------------------------------
    boolean RAT_KING_isBugging = false;
    Direction RAT_KING_lastBugDir = Direction.NORTH;

    // ---------------------------------------------------------
    // THE FUNCTION
    // ---------------------------------------------------------
    public Direction bugEscape(RobotController rc, Direction desired) throws GameActionException {
        
        // 1. If we are bugging, checking if we can stop (path to target is clear)
        if (RAT_KING_isBugging) {
            if (rc.canMove(desired)) {
                RAT_KING_isBugging = false;
            }
        }

        // 2. If we are NOT bugging, try to move direct
        if (!RAT_KING_isBugging) {
            if (rc.canMove(desired)) {
                RAT_KING_lastBugDir = desired; // Update history
                return desired;
            } else {
                RAT_KING_isBugging = true;     // Hit a wall, start tracking
                RAT_KING_lastBugDir = desired; // "Forward" is now into the wall
            }
        }

        // 3. Wall Following Logic (Right Hand on Wall)
        // Scan starting from 90 degrees right (to wrap corners) and sweep Left
        Direction check = RAT_KING_lastBugDir.rotateRight().rotateRight();
        
        for (int i = 0; i < 8; i++) {
            if (rc.canMove(check)) {
                RAT_KING_lastBugDir = check; // Remember the direction we actually took
                return check;
            }
            check = check.rotateLeft();
        }

        // 4. If trapped
        return Direction.CENTER;
    }

    /**
     * Checks if the path from start to end is clear by tracing the ray 
     * (simulating greedy movement) and checking tileState memory.
     * 
     * @param start         The starting location (usually rc.getLocation())
     * @param end           The target location we want to reach/access
     * @param canBreakDirt  True if the bot can dig through dirt obstacles
     * @return              -1 if the path is clear of Walls (and Dirt if we can't break it)
     */
    public int canGoStraight(MapLocation start, MapLocation end, boolean canBreakDirt) {
        MapLocation curr = start;

        // Limit loop to prevent infinite execution in weird cases, 
        // though strictly directionTo guarantees progress.
        int maxDist = Math.max(mapWidth, mapHeight) * 2; 

        for (int i = 0; i < maxDist; i++) {
            // If we have reached the target, the path is clear.
            // We usually treat the target tile as 'accessible' even if memory says dirt/wall
            // because an enemy bot implies it's actually passable (or they are flying).
            if (curr.equals(end)) {
                return -1;
            }

            // Get the next step towards the target
            Direction dir = curr.directionTo(end);
            if (dir == Direction.CENTER) {
                return -1; // We are already there
            }

            curr = curr.add(dir);

            // Don't check the target tile itself for obstacles, just the path *to* it.
            if (curr.equals(end)) {
                return -1;
            }

            // Check bounds just in case
            if (!Utils.inBounds(curr.x, curr.y, mapHeight, mapWidth)) {
                return curr.distanceSquaredTo(start);
            }

            // Check memory
            int idx = Utils.idx(curr.x, curr.y, mapHeight);
            byte state = tileState[idx];

            if (state == Constants.tileStates.WALL) {
                return curr.distanceSquaredTo(start);
            }
            if (state == Constants.tileStates.DIRT && !canBreakDirt) {
                return curr.distanceSquaredTo(start);
            }
            // If state is PASSABLE or 0 (unknown), we continue.
        }

        return curr.distanceSquaredTo(start); // Should logically not be reached if maxDist is sufficient
    }
    
    public void updateSharedInformation() throws GameActionException{
        this.currentLocation = rc.getLocation();
        if(!isRatKing){
            for(int i = 0; i < Constants.RAT_KINGS; i++){
                int roundPong = readArray(i*Constants.RAT_KING_BIT_SIZE+13, 1);
                if(roundPong == ourRatKing[i].lastRound){//dead
                    ourRatKing[i].alive = false;
                }else{
                    ourRatKing[i].alive = true;
                    ourRatKing[i].lastRound = roundPong;
                }
                if(ourRatKing[i].alive == true){
                    MapLocation e = new MapLocation(readArray(i*Constants.RAT_KING_BIT_SIZE, 6), readArray(i*Constants.RAT_KING_BIT_SIZE+6, 6));
                    ourRatKing[i].loc=e;
                    ourRatKing[i].critical = readArray(i*Constants.RAT_KING_BIT_SIZE+12, 1)==1;
                }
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
                        if(mineI<Constants.MAX_MINES){
                            mines[mineI] = a.loc;
                            mineI += 1;
                            setTarget();
                        }else{
                            //Log.warn("Too many mines ts cooked");
                        }
                    }

                }/*else if(a.type == 2){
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
            
                        }
                    }

                }*//*else if(a.type == 3){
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
                }*/
            }
        }
    }

    public void setTarget() {
        // ADJUSTABLE VARIABLE:
        // This is the "Curve". 
        // If set to 10: 
        //   - 1 known mine  = 10% chance to mine, 90% chance to scout.
        //   - 5 known mines = 50% chance to mine, 50% chance to scout.
        //   - 10+ mines     = 100% chance to mine.
        // You can move this to your Constants file.

        // 1. Calculate the probability to switch to mining mode
        double chanceToMine = 0.0;
        if (mineI > 0) {
            chanceToMine = (double) mineI / Constants.MINE_SATURATION_POINT;
            // Ensure probability doesn't exceed 100%
            if (chanceToMine > 1.0) chanceToMine = 1.0; 
        }

        // 2. Decide: Mine or Scout?
        boolean shouldMine = (rng.nextDouble() < chanceToMine);

        if (isRatKing || shouldMine) {
            // --- MINING LOGIC (Your original "if" block) ---
            MapLocation randomNearby = null;
            MapLocation absoluteClosest = null;
            
            int nearbyCount = 0;
            int closestDist = Integer.MAX_VALUE;

            for (int i = 0; i < mineI; i++) {
                int d = currentLocation.distanceSquaredTo(mines[i]);
                
                // Track closest
                if (d < closestDist) {
                    closestDist = d;
                    absoluteClosest = mines[i];
                }

                // Reservoir sampling for nearby mines
                if (d <= Constants.MINE_RADIUS) {
                    nearbyCount++;
                    if (rng.nextInt(nearbyCount) == 0) {
                        randomNearby = mines[i];
                    }
                }
            }

            targLoc = (randomNearby != null) ? randomNearby : absoluteClosest;

        } else {
            // --- SCOUTING LOGIC (Your original "else" block) ---
            // This runs if we know 0 mines, OR if we know mines but 
            // the dice roll decided we should keep scouting.
            int side = rng.nextInt(4);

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

    public int getNumRatKings(){
        int numRatKings = 0;
        for(int i = 0; i < Constants.RAT_KINGS; i++){
            if(ourRatKing[i].alive){
                numRatKings +=1;
            }
        }
        return numRatKings;
    }
}
