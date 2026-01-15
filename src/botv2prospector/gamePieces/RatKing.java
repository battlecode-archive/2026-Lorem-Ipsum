package botv2prospector.gamePieces;

import battlecode.common.Direction;
import battlecode.common.GameActionException;
import battlecode.common.GameConstants;
import battlecode.common.MapInfo;
import battlecode.common.MapLocation;
import battlecode.common.Message;
import battlecode.common.RobotController;
import battlecode.common.RobotInfo;
import battlecode.common.UnitType;
import botv2prospector.utils.*;
import botv2prospector.utils.ReportInfo.DecodedObject;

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
        super(rc,true);
        for (int i = 0; i < 5; i++) {
            int a = readArray(Constants.RAT_KING_BIT_SIZE * i, Constants.RAT_KING_BIT_SIZE);
            if (a == 0) {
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

            if (rc.canBuildRat(loc)) {
                rc.buildRat(loc);
                return true;
            }
        }
        return false;
    }

    public void writeLocation(MapLocation c) throws GameActionException {
        writeArray(myId * Constants.RAT_KING_BIT_SIZE, 6, c.x);
        writeArray(myId * Constants.RAT_KING_BIT_SIZE + 6, 6, c.y);
    }

    public void tick() throws GameActionException {
        MapInfo[] mapInfos = rc.senseNearbyMapInfos(UnitType.RAT_KING.visionConeRadiusSquared);
        handleMap(mapInfos,-1);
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
            /*if(target.getType() != UnitType.CAT && canGoStraight(currentLoc,target.location,true)){
                ReportInfo squeekReport = new ReportInfo();
                squeekReport.loc = target.location;
                squeekReport.type = 3;
                rc.squeak(squeekReport.encode());
            }*/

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
                if(r.type == UnitType.BABY_RAT){
                    trySpawnRat(rc, currentLoc, nearbyBots);
                }
            }

            MapLocation place = Utils.closestCell5x5(rc.getLocation(), target.location);

            if (place != null) {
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
        Log.info("We havee " + (rc.getAllCheese() + "") + " cheese in stock. Current cost to spawn rat: "
                + (rc.getCurrentRatCost() + ""));
        writeLocation(c);
        MapLocation currentLoc = rc.getLocation();
         if (rc.getCurrentRatCost() <= Constants.ALLOW_BUILD &&
                rc.getAllCheese() > Constants.RAT_SAFETY_THRESHOLD + rc.getCurrentRatCost()) {
            trySpawnRat(rc, currentLoc, nearbyBots);
        }
        /*
       // 1. Calculate Gross Income (The true power of your economy)
// Formula: (Change in Bank) + (Money we spent last turn)
int currentCheese = rc.getAllCheese();
int grossIncome = (currentCheese - lastTurnCheese) + cheeseSpentLastTurn;

// 2. Update Average Income (Exponential Moving Average)
// The 0.1 factor effectively creates an average over the last ~10 turns.
if (rc.getRoundNum() <= 1) {
    avgIncome = grossIncome; // Initialize
} else {
    avgIncome = (avgIncome * 0.9) + (grossIncome * 0.1);
}

// Reset expense tracker for the current turn
cheeseSpentLastTurn = 0; 

// 3. Define Thresholds
int currentRatCost = rc.getCurrentRatCost();
int criticalCost = 20; // ~0-7 Rats (Danger Zone)
int baseGoalCost = 50; // ~16 Rats (Base Goal)

// 4. Decision Logic
boolean shouldBuild = false;
int safetyBuffer = Constants.RAT_SAFETY_THRESHOLD; // e.g. 500

if (currentRatCost <= criticalCost) {
    // [SURVIVAL] We are dying. Ignore safety, build immediately.
    safetyBuffer = 0;
    shouldBuild = true;
} else if (currentRatCost < baseGoalCost) {
    // [BASE] We are building up to our 16 rat army. Build normally.
    shouldBuild = true;
} else {
    // [EXPANSION] We have >16 rats. 
    // Only build if our AVERAGE income supports constant production.
    // 20 income is roughly enough to sustain continuous rat production.
    if (avgIncome > 20) {
        shouldBuild = true;
    }
}

// 5. Execute Build
if (shouldBuild) {
    // Check if we can afford it (Cost + Safety Buffer)
    if (currentCheese >= currentRatCost + safetyBuffer) {
        // Attempt to spawn
        if (trySpawnRat(rc, currentLoc, nearbyBots)) {
            // Track the expense so next turn's income calculation is accurate
            cheeseSpentLastTurn += currentRatCost; 
        }
    }
}

// 6. Update Tracker (CRITICAL: Must be at end of turn logic)
lastTurnCheese = rc.getAllCheese();*/

        Message[] messages = rc.readSqueaks(rc.getRoundNum() - 1);
        for (Message message : messages) {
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
                            if (r.loc.equals(daReport.loc)) {
                                recievedAlready = true;
                                break;
                            }
                            j += 1;
                        }
                        break;
                    case 2:
                        // cat
                        // Should not happen for now
                        break;
                    case 3:
                        for (j = 0; j < reportI; j++) {
                            DecodedObject r = recievedReports[j];
                            if (r.id == daReport.id) {
                                recievedAlready = true;
                                break;
                            }
                        }
                        break;
                    default:
                        Log.warn("This is very wierd... recieved report that doesn't exist?");
                }
                if (!recievedAlready) {
                    writeArray(Constants.RAT_KING_BIT_SIZE * Constants.RAT_KINGS + reportI * Constants.REPORT_BIT_SIZE,
                            Constants.REPORT_BIT_SIZE, stuff);
                    Log.info("RECIEVE & STORED REPORT");
                    recievedReports[j] = daReport;
                    reportI += 1;
                } else {
                    if (daReport.type == 3) {
                        writeArray(Constants.RAT_KING_BIT_SIZE * Constants.RAT_KINGS + j * Constants.REPORT_BIT_SIZE,
                                Constants.REPORT_BIT_SIZE, stuff);
                    } else {
                        Log.info("RECIEVED REPORT, DUPLICATE");
                    }
                }
            } else {
                Log.info("RECIEVED REPORT, NO SPACE TO WRITE");
            }
        }

        /*if(targLoc != null){
            Direction d = rc.getLocation().directionTo(targLoc);
            if(rc.canMove(d)){
                rc.move(d);
            }
        }*/
    }
}
