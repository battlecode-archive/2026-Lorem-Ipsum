package botv4unknown.gamePieces;

import battlecode.common.Direction;
import battlecode.common.GameActionException;
import battlecode.common.GameConstants;
import battlecode.common.MapInfo;
import battlecode.common.MapLocation;
import battlecode.common.Message;
import battlecode.common.RobotController;
import battlecode.common.RobotInfo;
import battlecode.common.UnitType;
import botv4unknown.utils.*;
import botv4unknown.utils.ReportInfo.DecodedObject;

public class RatKing extends GamePiece {
    int spawned = 0;
    int reportI = 0;
    int myId = -1;
    DecodedObject[] recievedReports = new DecodedObject[50];
    // Tracks the cheese balance at the end of the previous turn
    int lastTurnCheese = 0;
    // Tracks how much we spent on units in the previous turn
    int cheeseSpentLastTurn = 0;
    // The calculated average income (Initialized to 0)
    double avgIncome = 0;

    public RatKing(battlecode.common.RobotController rc) throws GameActionException {
        super(rc, true);
        myId = 0;
    }
    public RatKing(battlecode.common.RobotController rc, RatKingInfo[] oldRatKingData) throws GameActionException {
        super(rc, true);
        System.out.println("HI");
        ourRatKing = oldRatKingData;
        updateSharedInformation();
        for (int i = 0; i < Constants.RAT_KINGS; i++) {
            if (!ourRatKing[i].alive) {
                myId = i;
                break;
            }
        }
        if (myId == -1) {
            rc.disintegrate();
        }
    }

    public void writeArray(int bitNum, int numBits, int value) throws GameActionException {
        int startIdx = bitNum / 10;
        int endIdx = (bitNum + numBits - 1) / 10;

        int shift = 0;

        for (int i = startIdx; i <= endIdx; i++) {
            int entry = rc.readSharedArray(i);

            int lo = (i == startIdx) ? bitNum % 10 : 0;
            int hi = (i == endIdx) ? (bitNum + numBits - 1) % 10 : 9;

            int width = hi - lo + 1;
            int mask = ((1 << width) - 1) << lo;

            int bits = ((value >> shift) & ((1 << width) - 1)) << lo;

            // clear target region, then write
            entry = (entry & ~mask) | bits;

            rc.writeSharedArray(i, entry);

            shift += width;
        }
    }

    Direction preferredSpawnDir(
            MapLocation me,
            RobotInfo[] nearbyRobots) {

        RobotInfo best = null;
        int bestDist = Integer.MAX_VALUE;

        for (RobotInfo r : nearbyRobots) {
            if (r.team != myTeam) {
                int d = me.distanceSquaredTo(r.location);
                if (d < bestDist) {
                    bestDist = d;
                    best = r;
                }
            }
        }

        if (best != null) {
            return me.directionTo(best.location);
        }

        return Direction.CENTER;
    }

    Direction[] spawnSweep(Direction base) {
        if (base == Direction.CENTER) {
            return Constants.directions;
        }

        return new Direction[] {
                base,
                base.rotateLeft(),
                base.rotateRight(),
                base.rotateLeft().rotateLeft(),
                base.rotateRight().rotateRight(),
                base.opposite(),
                base.opposite().rotateLeft(),
                base.opposite().rotateRight()
        };
    }

    boolean trySpawnRat(
            RobotController rc,
            MapLocation currentLoc,
            RobotInfo[] nearbyRobots) throws GameActionException {

        Direction pref = preferredSpawnDir(currentLoc, nearbyRobots);
        Direction[] order = spawnSweep(pref);

        int tries = 0;
        for (Direction d : order) {
            if (tries++ >= 10)
                break;

            MapLocation loc = currentLoc.translate(
                    d.dx * GameConstants.BUILD_DISTANCE_SQUARED,
                    d.dy * GameConstants.BUILD_DISTANCE_SQUARED);
            if(rc.canSenseLocation(loc)){
                MapInfo inf = rc.senseMapInfo(loc);
                if(inf.isDirt()){
                    if(rc.canRemoveDirt(loc)){
                        rc.removeDirt(loc);
                    }
                }
                if (rc.canBuildRat(loc)) {
                    rc.buildRat(loc);
                    return true;
                }
            }
        }
        return false;
    }

    public void writeLocation(MapLocation c) throws GameActionException {
        writeArray(myId * Constants.RAT_KING_BIT_SIZE, 6, c.x);
        writeArray(myId * Constants.RAT_KING_BIT_SIZE + 6, 6, c.y);
        writeArray(myId * Constants.RAT_KING_BIT_SIZE + 12, 1,
                (rc.getHealth() <= Constants.RAT_KING_CRITICAL_THRESHOLD ? 1 : 0));
        writeArray(myId * Constants.RAT_KING_BIT_SIZE + 13, 1, rc.getRoundNum() % 2);
    }

    public void tick() throws GameActionException {
        RAT_KING_SHOULD_MOVE_CHEESE = false;
        MapInfo[] mapInfos = rc.senseNearbyMapInfos(-1);
        handleMap(mapInfos, -1);
        updateSharedInformation();



        RobotInfo[] nearbyBots = rc.senseNearbyRobots();
        RobotInfo[] threats = Utils.filterThreats(nearbyBots, myTeam);
        if (threats.length > 0) {
            // 1. Attack highest priority target
            RobotInfo target = threats[0];
            for (RobotInfo r : threats) {
                if (r != null && (r.type == UnitType.CAT ||
                        r.location.distanceSquaredTo(rc.getLocation()) < target.location
                                .distanceSquaredTo(rc.getLocation()))) {
                    target = r;
                }
            }
            MapLocation currentLoc = rc.getLocation();
            if (target.getType() != UnitType.CAT && canGoStraight(currentLoc, target.location, true)==-1) {
                ReportInfo squeekReport = new ReportInfo();
                squeekReport.loc = target.location;
                switch (target.getType()) {
                    case UnitType.CAT:
                        squeekReport.type = 4;
                        break;
                    case UnitType.BABY_RAT:
                        squeekReport.type = 2;
                        break;
                    case UnitType.RAT_KING:
                        squeekReport.type = 3;
                        break;
                }
                rc.squeak(squeekReport.encode());
            }

            if (rc.canAttack(target.location)) {
                rc.attack(target.location);
            }

            // 2. Move away optimally
            Direction escape = bestEscapeDir(rc, threats);
            boolean movedOrDug = false;

            // 1. Dig if blocking escape
            if (escape != Direction.CENTER) {
                MapLocation dirt = Utils.blockingDirt3x3(rc, escape);
                if (dirt != null && Utils.shouldDig3x3(rc, escape, threats)
                        && rc.canRemoveDirt(dirt)) {

                    rc.removeDirt(dirt);
                }
            }

            // 2. Move if we didn't dig
            if (!movedOrDug && escape != Direction.CENTER) {
                Direction moveDir = bugEscape(rc, escape);
                if (moveDir != Direction.CENTER && rc.canMove(moveDir)) {
                    rc.move(moveDir);
                    currentLoc.add(moveDir);
                    movedOrDug = true;
                }
            }
            currentLoc = rc.getLocation();

            // 3. ALWAYS attempt dirt placement or rat placement
            target = threats[0];
            for (RobotInfo r : threats) {
                if (r.type == UnitType.CAT ||
                        r.location.distanceSquaredTo(rc.getLocation()) < target.location
                                .distanceSquaredTo(rc.getLocation())) {
                    target = r;
                }
                if (r.type == UnitType.BABY_RAT && canGoStraight(currentLoc, r.location, true)==-1
                        && rc.getCurrentRatCost() <= Constants.PANIC_BUILD_RAT) {
                    trySpawnRat(rc, currentLoc, nearbyBots);
                }
            }

            MapLocation place = Utils.closestCell5x5(rc.getLocation(), target.location);

            if (place != null && canGoStraight(target.location, currentLoc, true)==-1) {
                if ((target.type == UnitType.CAT ? rc.canPlaceCatTrap(place) : rc.canPlaceRatTrap(place))) {
                    if (target.type == UnitType.CAT) {
                        rc.placeCatTrap(place);
                    } else
                        rc.placeRatTrap(place);
                } else if (rc.canPlaceDirt(place)) {
                    rc.placeDirt(place);
                }

            }
        }

        MapLocation c = rc.getLocation();
        writeLocation(c);
        MapLocation currentLoc = rc.getLocation();
        if(mineI == 0){ //if no mines
            if(rc.getCurrentRatCost() <= Constants.EXPLORE_BUILD_RAT){
                trySpawnRat(rc, currentLoc, nearbyBots);
            }
        }else if(rc.getAllCheese() > Constants.INFINITE_BUILD){
            trySpawnRat(rc, currentLoc, nearbyBots);
        }else {
            // 1. Gather Inputs
            int currentRatCost = rc.getCurrentRatCost();
            int currentCheese = rc.getAllCheese();
            int numKnownMines = mineI; // Ensure mineI is tracked in your code

            // 2. Calculate Population Cap
            int baseCap = Constants.BASE_BUILD_RAT;

            // MINE BONUS: +5 Cost (approx 2 rats) per known mine.
            int mineBonus = numKnownMines * Constants.MINE_BONUS;

            // WEALTH BONUS: Only kick in if we have PROFIT (Cheese > 2500).
            // For every 200 cheese above 2500, we add +10 cost.
            // At start (2500 cheese), this is 0.
            int excessCheese = Math.max(0, currentCheese - Constants.EXTRA_BUILD);
            int wealthBonus = (excessCheese / Constants.CHEESE_PER_BONUS) * Constants.BONUS_PER_X_CHEESE;

            int maxAllowedCost = baseCap + mineBonus + wealthBonus;

            // 3. Safety Buffer Logic
            // Standard: Keep 500 cheese.
            // Panic: If we drop below Cost 20 (<7 rats), spend everything (Buffer 0).
            int safetyBuffer = (currentRatCost <= Constants.PANIC_BUILD_RAT) ? 0 : Constants.RAT_SAFETY_THRESHOLD;

            // 4. Decision Logic
            boolean underCap = (currentRatCost <= maxAllowedCost);
            boolean canAfford = (currentCheese >= currentRatCost + safetyBuffer);
            boolean isDirtCheap = (currentRatCost <= Constants.DIRT_CHEAP_RAT && currentCheese >= Constants.DIRT_CHEAP_RAT); // Survival
                                                                                                                            // failsafe

            if ((underCap && canAfford) || isDirtCheap) {
                trySpawnRat(rc, currentLoc, nearbyBots);
            }
        }

        Message[] messages = rc.readSqueaks(-1);
        for (Message message : messages) {
            //if(i > Constants.MAX_MESSAGES_READ) break;
            if (Constants.RAT_KING_BIT_SIZE * Constants.RAT_KINGS + reportI * Constants.REPORT_BIT_SIZE
                    + Constants.REPORT_BIT_SIZE < 640) {
                int stuff = message.getBytes();
                boolean recievedAlready = false;
                DecodedObject daReport = ReportInfo.decode(stuff);
                int j = 0;
                switch (daReport.type) {
                    case 1:
                        // Gold mine
                        for (j = 0; j < reportI; j++) {
                            DecodedObject r = recievedReports[j];
                            if(r == null){ break; }
                            if (r.loc.equals(daReport.loc)) {
                                recievedAlready = true;
                                break;
                            }
                            j += 1;
                        }
                        break;
                    default:
                        recievedAlready = true;
                }
                if (!recievedAlready) {
                    // FIND A FREE SLOT
                    // We cannot trust local 'reportI'. We must find the next 0 in the shared array
                    // starting after the RatKing reserved area.

                    int writeIndex = -1;
                    int maxReports = 50; // Or however many fit

                    for (int k = 0; k < maxReports; k++) {
                        int offset = Constants.RAT_KING_BIT_SIZE * Constants.RAT_KINGS + k * Constants.REPORT_BIT_SIZE;
                        // Check if this slot is empty (0)
                        if (offset + Constants.REPORT_BIT_SIZE < 640) {
                            int existing = readArray(offset, Constants.REPORT_BIT_SIZE);
                            if (existing == 0) {
                                writeIndex = k;
                                break;
                            }
                        } else {
                            break;
                        }
                    }

                    if (writeIndex != -1) {
                        writeArray(
                                Constants.RAT_KING_BIT_SIZE * Constants.RAT_KINGS
                                        + writeIndex * Constants.REPORT_BIT_SIZE,
                                Constants.REPORT_BIT_SIZE, stuff);
                        // Update local cache
                        recievedReports[reportI] = daReport; // Keep local cache for 'recievedAlready' checks
                        reportI++;
                    }
                }
            } else {
                System.out.println("TOO FULL. THis many reports: " + reportI);

            }
        }
        if(RAT_KING_SHOULD_MOVE_CHEESE){
            Direction d = rc.getLocation().directionTo(RAT_KING_NEW_CHEESE_LOC);
            Direction moveDir = bugEscape(rc, d);
            if (moveDir != Direction.CENTER) {
                currentLoc.add(moveDir);
                rc.move(moveDir);
            }
        }else if (targLoc != null) {
            if (rc.getLocation().distanceSquaredTo(targLoc) > Constants.RAT_KING_MOVE_DIST) {
                Direction d = rc.getLocation().directionTo(targLoc);
                Direction moveDir = bugEscape(rc, d);
                if (moveDir != Direction.CENTER) {
                    currentLoc.add(moveDir);
                    rc.move(moveDir);
                }
            }
        }
        if(Constants.LOG_LINES){
            rc.setIndicatorString("Chilling. Rat King Number: " + myId + " targLoc: " + targLoc + " Current rat spawn cost " + rc.getCurrentRatCost());
        }
    }

    @Override
    public void setTarget() {
        if (mineI == 0) return;
        if (mineI == 1) {
            targLoc = mines[0];
            return;
        }

        // 1. Calculate how many kings are near each mine
        int[] numNear = new int[mineI];
        for (int i = 0; i < mineI; i++) {
            for (int j = 0; j < Constants.RAT_KINGS; j++) {
                if (j == myId) continue; // Don't count yourself
                if(ourRatKing[j] == null) continue;
                if(!ourRatKing[j].alive) continue;
                // Check if this other rat king is within range of the mine
                if (ourRatKing[j].loc.distanceSquaredTo(mines[i]) <= Constants.RAT_KING_MOVE_DIST) {
                    numNear[i]++;
                }
            }
        }

        // 2. Select the mine with the LOWEST count
        int bestIndex = -1;
        int minCount = Integer.MAX_VALUE;
        int closestDist = Integer.MAX_VALUE;

        for (int i = 0; i < mineI; i++) {
            int currentDist = currentLocation.distanceSquaredTo(mines[i]);

            // Logic: found a mine with FEWER kings
            if (numNear[i] < minCount) {
                minCount = numNear[i];
                bestIndex = i;
                closestDist = currentDist;
            } 
            // Logic: found a mine with SAME amount of kings, but CLOSER to me
            else if (numNear[i] == minCount) {
                if (currentDist < closestDist) {
                    bestIndex = i;
                    closestDist = currentDist;
                }
            }
        }

        // 3. Set the target
        if (bestIndex != -1) {
            targLoc = mines[bestIndex];
        }
    }
}
