package botv1fighter4RUSH.gamePieces;

import battlecode.common.Direction;
import battlecode.common.GameActionException;
import battlecode.common.MapInfo;
import battlecode.common.MapLocation;
import battlecode.common.RobotInfo;
import battlecode.common.UnitType;
import botv1fighter4RUSH.utils.Constants;
import botv1fighter4RUSH.utils.Log;
import botv1fighter4RUSH.utils.ReportInfo;
import botv1fighter4RUSH.utils.Utils;

public class Soldier extends BabyRat {
    ReportInfo[] reports = new ReportInfo[Constants.MAX_REPORTS];
    int reportI = 0;
    int lastCatSighting = 0;
    int timeSpentScouting = 0;
    int timeAttacking = 0;
    MapLocation enemySpawn;
    int targetKingI = -1; // -1 = enemy spawn, -2 = our king, 0-4 means enemy king confirmed lok
    RobotInfo nearestEnemyInfo = null;

    public Soldier(battlecode.common.RobotController rc) throws GameActionException {
        super(rc, true);
        updateSharedInformation();
        enemySpawn = new MapLocation(mapWidth - 1 - currentLocation.x, mapHeight - 1 - currentLocation.y);
        setTarget();
    }

    public void setTarget() {
        // Enemy spawn or our rat king at random.
        if (rng.nextFloat() < Constants.SOLDIER_AGRESSIVENESS) {
            // rush enemy king
            if (ratKingI != 0) {
                // has a rat king repor
                targetKingI = rng.nextInt(ratKingI);
            } else {
                targetKingI = -1; // enemy spanw;
            }
        } else {
            targetKingI = -2;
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
            Log.info("Transfered " + (rawCheese + "") + " cheese. Switched to scout mode.");
            Log.stateChange(2, rSTATE);
        }
        rawCheese = rc.getRawCheese();

        for (MapInfo mapInfo : mapInfos) {
            if (rawCheese < Constants.MAX_RAW_CHEESE && mapInfo.getCheeseAmount() > 0) {
                // collect cheese
                MapLocation theLoc = mapInfo.getMapLocation();
                int a = theLoc.distanceSquaredTo(currentLocation);
                if (rSTATE != Constants.BABY_STATES.REPORT && cheeseDistSq == -1 || a < cheeseDistSq) {
                    cheeseTarget = theLoc;
                    cheeseDistSq = a;
                    rSTATE = Constants.BABY_STATES.MINE;
                    Log.stateChange(2, rSTATE);
                }
            }
        }

        RobotInfo[] nearbyBots = rc.senseNearbyRobots();
        currentLocation = rc.getLocation();
        int nearestEnemyDist = Integer.MAX_VALUE;
        for (RobotInfo bot : nearbyBots) {
            int dist = currentLocation.distanceSquaredTo(bot.location);
            if (bot.type == UnitType.CAT) {
                if (dist <= nearestEnemyDist) {
                    rSTATE = Constants.BABY_STATES.CAT;
                    Log.stateChange(2, rSTATE);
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
                    Log.stateChange(2, rSTATE);
                    timeAttacking = 0;
                    attemptAttack(nearestEnemyInfo);

                }
            }
        }

        MapLocation targLoc;
        switch (targetKingI) {
            case -1: // enemy spanw
                targLoc = enemySpawn;
                break;
            case -2: // our king
                targLoc = nearestKing();
                break;
            default:// other rat king
                targLoc = ratKingLoc[targetKingI];
                break;
        }

        if (rSTATE == Constants.BABY_STATES.SCOUT) {
            if (targetKingI == -2) {
                if (currentLocation.distanceSquaredTo(targLoc) <= Constants.SOLDIER_DEFENSE_DIST) {
                    if (rc.canTurn()) {
                        dir = dir.rotateRight();
                        rc.turn(dir);
                    }
                } else {
                    moveToTarget(targLoc);
                }
            } else {
                moveToTarget(targLoc);
            }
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
                    Log.stateChange(2, rSTATE);
                    setTarget();
                }
            }
            if (rc.canPickUpCheese(cheeseTarget)) {
                rc.pickUpCheese(cheeseTarget);
                cheeseDistSq = -1;
                rSTATE = Constants.BABY_STATES.SCOUT;
                Log.stateChange(2, rSTATE);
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
        } else if (rSTATE == Constants.BABY_STATES.ATTAK) {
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
