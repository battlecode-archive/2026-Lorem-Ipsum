package botv1fighter4RUSH.gamePieces;

import battlecode.common.Direction;
import battlecode.common.GameActionException;
import battlecode.common.GameConstants;
import battlecode.common.MapInfo;
import battlecode.common.MapLocation;
import battlecode.common.RobotInfo;
import battlecode.common.UnitType;
import botv1fighter4RUSH.utils.Constants;
import botv1fighter4RUSH.utils.Log;
import botv1fighter4RUSH.utils.ReportInfo;
import botv1fighter4RUSH.utils.Utils;

public class Scout extends BabyRat {
    ReportInfo[] reports = new ReportInfo[Constants.MAX_REPORTS];
    int reportI = 0;
    int lastCatSighting = 0;
    int timeSpentScouting = 0;

    MapLocation enemySpawn;
    MapLocation targLoc;
    int timeAttacking;
    RobotInfo nearestEnemyInfo = null;

    public Scout(battlecode.common.RobotController rc) throws GameActionException {
        super(rc, true);
        setTarget();
        enemySpawn = new MapLocation(mapWidth - 1 - currentLocation.x, mapHeight - 1 - currentLocation.y);
    }

    public void setTarget() {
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

    public void tick() throws battlecode.common.GameActionException {
        attemptRatKing();
        updateSharedInformation();
        MapInfo[] mapInfos = rc.senseNearbyMapInfos(UnitType.BABY_RAT.visionConeRadiusSquared);
        int rawCheese = rc.getRawCheese();
        handleMap(mapInfos,99999);
        if (rc.canTransferCheese(nearestKing(), rawCheese)) {
            rc.transferCheese(nearestKing(), rawCheese);
            rSTATE = Constants.BABY_STATES.SCOUT;
            Log.stateChange(0, rSTATE);
            Log.info("Transfered " + (rawCheese + "") + " cheese. Switched to scout mode.");
        }
        for (MapInfo mapInfo : mapInfos) {
            if (rawCheese < Constants.MAX_RAW_CHEESE && mapInfo.getCheeseAmount() > 0) {
                // collect cheese
                MapLocation theLoc = mapInfo.getMapLocation();
                int a = theLoc.distanceSquaredTo(currentLocation);
                if (rSTATE != Constants.BABY_STATES.REPORT && cheeseDistSq == -1 || a < cheeseDistSq) {
                    cheeseTarget = theLoc;
                    cheeseDistSq = a;
                    rSTATE = Constants.BABY_STATES.MINE;
                    Log.stateChange(0, rSTATE);
                }
            }
            if (mapInfo.hasCheeseMine()) {
                // CHEESE MINE!!!!!!!!!!!!!!!!!!
                MapLocation theLoc = mapInfo.getMapLocation();
                boolean exists = false;
                for (int i = 0; i < mineI; i++) {
                    if (mines[i].equals(theLoc)) {
                        exists = true;
                        break;
                    }
                }
                if (!exists) {
                    if (reportI < Constants.MAX_REPORTS) {
                        rSTATE = Constants.BABY_STATES.REPORT;
                        ReportInfo report = new ReportInfo();
                        report.type = 1;
                        report.loc = theLoc;
                        reports[reportI] = report;
                        reportI += 1;
                        Log.stateChange(0, rSTATE);
                    } else {
                        Log.warn("[SCOUT] New mine found, but WAYY too manyr eports");
                    }
                }
            }
        }

        RobotInfo[] nearbyBots = rc.senseNearbyRobots();
        int nearestEnemyDist = Integer.MAX_VALUE;
        for (RobotInfo bot : nearbyBots) {
            int dist = currentLocation.distanceSquaredTo(bot.location);
            if (bot.type == UnitType.CAT) {
                if (dist <= nearestEnemyDist) {
                    rSTATE = Constants.BABY_STATES.CAT;
                    Log.stateChange(0, rSTATE);
                    nearestEnemyInfo = bot;
                    nearestEnemyDist = dist;
                }
            } else if (bot.team != myTeam) {
                // Enemy
                if (dist < nearestEnemyDist) {
                    rSTATE = Constants.BABY_STATES.ATTAK;
                    nearestEnemyInfo = bot;
                    nearestEnemyDist = (nearestEnemyInfo.getType() == UnitType.RAT_KING ? 0 : dist);
                    Log.info("Enemy Spotted. Is rat king "
                            + (nearestEnemyInfo.getType() == UnitType.RAT_KING ? "true" : "false") + " at x: "
                            + (nearestEnemyInfo.location.x + "") + " y: " + (nearestEnemyInfo.location.y + ""));
                    Log.stateChange(0, rSTATE);
                    timeAttacking = 0;
                    attemptAttack(nearestEnemyInfo);

                }
            }
            // REPORT
            if (bot.type == UnitType.RAT_KING && bot.getTeam() != myTeam) {
                // ENEMY RAT KING!!!!!!!!!!!!!!!!!!
                MapLocation theLoc = bot.location;
                boolean exists = false;
                for (int i = 0; i < ratKingI; i++) {
                    if (ratKingsid[i] == bot.ID) {
                        if (ratKingLoc[i].distanceSquaredTo(theLoc) <= 16) {
                            exists = true;
                            break;
                        }
                    }
                }
                if (!exists) {
                    if (reportI < Constants.MAX_REPORTS) {
                        rSTATE = Constants.BABY_STATES.REPORT;
                        ReportInfo report = new ReportInfo();
                        report.type = 3;
                        report.loc = theLoc;
                        report.id = bot.ID;
                        reports[reportI] = report;
                        reportI += 1;
                        Log.stateChange(0, rSTATE);
                    } else {
                        Log.warn("New ratking found, but WAYY too manyr eports");
                    }
                }
            }
        }

        if (rSTATE == Constants.BABY_STATES.SCOUT) {
            moveToTarget(targLoc);
            timeSpentScouting += 1;
            if (timeSpentScouting >= Constants.SCOUT_TARGET_RESET_TIME
                    || currentLocation.distanceSquaredTo(targLoc) <= Constants.SCOUT_TARGET_RESET_LOC) {
                timeSpentScouting = 0;
                setTarget();
            }
        } else if (rSTATE == Constants.BABY_STATES.MINE) {
            moveToTarget(cheeseTarget);
            if (rc.canSenseLocation(cheeseTarget)) {
                MapInfo a = rc.senseMapInfo(cheeseTarget);
                if (a.getCheeseAmount() == 0) {
                    cheeseDistSq = -1;
                    rSTATE = Constants.BABY_STATES.SCOUT;
                    Log.stateChange(0, rSTATE);
                    setTarget();
                }
            }
            if (rc.canPickUpCheese(cheeseTarget)) {
                rc.pickUpCheese(cheeseTarget);
                cheeseDistSq = -1;
                rSTATE = Constants.BABY_STATES.RETURN;
                Log.stateChange(0, rSTATE);
                rawCheese = rc.getRawCheese();
                if (rawCheese > Constants.MAX_RAW_CHEESE) {
                    int removal = rawCheese - Constants.MAX_RAW_CHEESE;
                    for (Direction e : Constants.directions) {
                        MapLocation dropLoc = currentLocation.add(e);
                        if (rc.canTransferCheese(dropLoc, removal)) {
                            rc.transferCheese(dropLoc, removal);
                            rawCheese -= removal;
                            break;
                        }
                    }
                }
            }
        } else if (rSTATE == Constants.BABY_STATES.RETURN) {
            moveToTarget(nearestKing());
        } else if (rSTATE == Constants.BABY_STATES.CAT) {

            boolean isThreateningKing = false;

            // 1. Check if the cat is near any of our Rat Kings
            if (nearestEnemyInfo != null) {
                for (MapLocation kingLoc : ourRatKing) {
                    // Check if King exists and Cat is within ~7 tiles (49 distSq)
                    if (kingLoc != null && nearestEnemyInfo.location.distanceSquaredTo(kingLoc) <= 49) {
                        isThreateningKing = true;
                        break;
                    }
                }
            }

            // 2. Decide Movement
            if (isThreateningKing) {
                // DEFEND: The Cat is too close to our King -> Attack (Move to engage)
                moveToTarget(nearestEnemyInfo.location);
            } else {
                // LURE: The Cat is safe distance from King -> Kite it away
                if (currentLocation.distanceSquaredTo(enemySpawn) < Constants.CAT_LURE_DIST) {
                    moveToTarget(enemySpawn);
                } else if (nearestEnemyInfo != null) {
                    // Move Perpendicular (90 degrees) to the Cat
                    Direction toCat = currentLocation.directionTo(nearestEnemyInfo.location);
                    Direction d = toCat.rotateRight().rotateRight();

                    // Simple check: if blocked right, try left
                    if (!canEnter(d)) {
                        d = toCat.rotateLeft().rotateLeft();
                    }
                    moveOrDig(d);
                }
            }

            // 3. State Maintenance
            lastCatSighting += 1;
            if (lastCatSighting >= Constants.SCOUT_CAT_LURE) {
                lastCatSighting = 0;
                rSTATE = Constants.BABY_STATES.SCOUT;
                Log.stateChange(0, rSTATE);
            }
        } else if (rSTATE == Constants.BABY_STATES.REPORT) {
            moveToTarget(nearestKing());
            if (nearestKing().distanceSquaredTo(currentLocation) < GameConstants.SQUEAK_RADIUS_SQUARED
                    && reportI != 0) {
                reportI -= 1;
                int a = reports[reportI].encode();
                rc.squeak(a);
                Log.info("REPORTED TO KING");
            } else if (reportI == 0) {
                Log.info("REPORTS OVER. SWITCHING TO SCOUT MODE");
                rSTATE = Constants.BABY_STATES.SCOUT;
                Log.stateChange(0, rSTATE);
            }
        } else if (rSTATE == Constants.BABY_STATES.ATTAK) {
            timeAttacking += 1;
            if (timeAttacking > Constants.MAX_ATTACK_TIME) {
                timeAttacking = 0;
                rSTATE = Constants.BABY_STATES.SCOUT;
                Log.stateChange(2, rSTATE);
            }
            if (rc.canTurn()) {
                Direction d = currentLocation.directionTo(nearestEnemyInfo.location);
                if (d != Direction.CENTER)
                    dir = currentLocation.directionTo(nearestEnemyInfo.location);
                rc.turn(dir);
            }
            attemptAttack(nearestEnemyInfo);
            timeAttacking += 1;
            if (timeAttacking > Constants.MAX_ATTACK_TIME || nearestEnemyInfo == null) {
                timeAttacking = 0;
                rSTATE = Constants.BABY_STATES.SCOUT;
                Log.stateChange(2, rSTATE);
            } else {
                if (rc.canTurn()) {
                    Direction d = currentLocation.directionTo(nearestEnemyInfo.location);
                    if (d != Direction.CENTER)
                        dir = d;
                    rc.turn(dir);
                }
                attemptAttack(nearestEnemyInfo);

                if (!(nearestEnemyInfo.getType() == UnitType.RAT_KING
                        && Utils.isAdjacentToRatKing(currentLocation, nearestEnemyInfo.location)))
                    moveToTarget(nearestEnemyInfo.location);
            }
        }
        if (rc.canTurn())
            rc.turn(dir);
    }

}
