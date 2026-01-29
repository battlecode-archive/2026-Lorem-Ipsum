package botv4unknown.gamePieces;

import battlecode.common.Direction;
import battlecode.common.GameActionException;
import battlecode.common.GameConstants;
import battlecode.common.MapInfo;
import battlecode.common.MapLocation;
import battlecode.common.Message;
import battlecode.common.RobotInfo;
import battlecode.common.UnitType;
import botv4unknown.utils.Constants;
import botv4unknown.utils.Log;
import botv4unknown.utils.Memory;
import botv4unknown.utils.ReportInfo;
import botv4unknown.utils.Utils;

public class Miner extends BabyRat {
    int lastCatSighting = 0;
    int timeSpentScouting = 0;
    int timeAttacking;
    RobotInfo nearestEnemyInfo = null;
    ReportInfo[] reports = new ReportInfo[Constants.MAX_REPORTS];
    int reportI = 0;
    int timeInCatState = 0;
    Memory[] memories = new Memory[Constants.MAX_MEMORY];
    int memoryCheckedEmptyThisRound = 0;
    MapLocation criticalLoc = null;
    int carryingFor = 0;

    public Miner(battlecode.common.RobotController rc) throws GameActionException {
        super(rc, true);
        setTarget();
    }

    public void addMem(int ROUND_NUM, MapLocation loc, UnitType type, boolean friend) {
        int memId = -1;
        for (int i = memoryCheckedEmptyThisRound; i < Constants.MAX_MEMORY; i++) {
            if (memories[i] == null || memories[i].isStale(ROUND_NUM)) {
                memId = i;
                break;
            }
            memoryCheckedEmptyThisRound +=1;
        }
        if (memId != -1) {
            Memory myMem = new Memory();
            myMem.robotLoc = loc;
            myMem.type = type;
            myMem.round = ROUND_NUM;
            myMem.friend = friend;
            memories[memId] = myMem;
        } else {
            // Log.warn("Memory too full");
        }
    }

    public void runAttackSequence(int roundNum) throws GameActionException {
        /*
         * if (rc.canTurn()) {
         * Direction d = currentLocation.directionTo(nearestEnemyInfo.location);
         * if (d != Direction.CENTER)
         * dir = d;
         * rc.turn(dir);
         * }
         */
        // attemptAttack(nearestEnemyInfo);
        boolean isAdjacent = false;
        MapLocation attackLoc = null;
        switch (nearestEnemyInfo.type) {
            case UnitType.RAT_KING:
                if (Utils.isAdjacentToRatKing(currentLocation, nearestEnemyInfo.location))
                    isAdjacent = true;
                attackLoc = Utils.closestCell3x3(nearestEnemyInfo.location, rc.getLocation());
                break;
            case UnitType.BABY_RAT:
                if (Math.abs(nearestEnemyInfo.location.x - currentLocation.x) <= 1
                        && Math.abs(nearestEnemyInfo.location.y - currentLocation.y) <= 1)
                    isAdjacent = true;
                attackLoc = nearestEnemyInfo.location;
                break;
            case UnitType.CAT:
                break;
        }
        Direction toEnemy = currentLocation.directionTo(attackLoc);
        if(rc.canTurn(toEnemy)){
            rc.turn(toEnemy);
        }
        if (!isAdjacent) {
            moveToTarget(nearestEnemyInfo.location);
        }
        int cheese = Utils.calculateCheeseNeeded(nearestEnemyInfo.health);
        if (cheese <= Constants.MAX_CHEESE_PER_ATTACK) {
            if (rc.canAttack(attackLoc, cheese)) {
                rc.attack(attackLoc, cheese);
            }
        } else {
            // Only attempt to PICK UP if the enemy is strong
            if(rc.canCarryRat(nearestEnemyInfo.location)){
                rc.carryRat(nearestEnemyInfo.location);
                Direction d = goodThrowDir(roundNum, false);
                carryingFor = 0;
                if(d != null){
                    boolean isGood = false;
                    boolean shouldTurn = false;
                    if(!dir.equals(d)){
                        if(rc.canTurn()){
                            shouldTurn = true;
                            isGood = true;
                        }
                    }else{
                        isGood = true;
                    }
                    if(isGood){
                        if(shouldTurn){
                            rc.turn(d);
                            dir = d;
                        }
                        if(rc.canThrowRat()){
                            rc.throwRat();
                            //System.out.println("Thrown rat!");
                        }
                    }
                }
            }
            //if (checkForRatnapTargets(info)) return;
            if (rc.canAttack(attackLoc)) {
                rc.attack(attackLoc);
            }
        }
        /*
         * if (!(nearestEnemyInfo.getType() == UnitType.RAT_KING
         * && ))
         * moveToTarget(nearestEnemyInfo.location);
         */
    }

    private Direction goodThrowDir(int roundNum, boolean outOfTime){
        /*if(Clock.getBytecodesLeft()<2000){
            return null;
        }*/
        int[] scores = new int[Constants.directions.length];
        int[] distances = new int[Constants.directions.length];
        for(int i = 0; i < distances.length;i++){
            distances[i]=-1;
        }
        Direction[] ALL_DIRECTIONS = Direction.allDirections();
        for(int i = 0; i < ALL_DIRECTIONS.length-1; i++){// -1 bc we don't want to include Direction.CENTER
            int dVal = canGoStraight(currentLocation, currentLocation.translate(ALL_DIRECTIONS[i].dx*5, ALL_DIRECTIONS[i].dy*5), false);    
            if( dVal != -1){
                scores[ALL_DIRECTIONS[i].ordinal()] = Constants.THROWING_SCORES.WALL;
                distances[ALL_DIRECTIONS[i].ordinal()] = dVal;
            }
        }
        
        for(int i =0 ; i< Constants.MAX_MEMORY; i++){
            if(memories[i] == null){
                break;
            }
            int dSq = currentLocation.distanceSquaredTo(memories[i].robotLoc);
            if(!memories[i].isStale(roundNum) && canGoStraight(currentLocation, memories[i].robotLoc, false)==-1 && dSq > 2){
                if(memories[i].type==UnitType.RAT_KING && dSq <= 49 && Utils.isAlignedWithTolerance(currentLocation, memories[i].robotLoc, 1)){
                    Direction d = currentLocation.directionTo(memories[i].robotLoc);
                    if(d.equals(Direction.CENTER)) continue;
                    if(dSq >= distances[d.ordinal()] && distances[d.ordinal()] != -1) continue;
                    scores[d.ordinal()] = Constants.THROWING_SCORES.ENEMY_RAT_KING;
                    //find index of d in Constants.directions and fill score with that
                    ///System.out.println("Rat King could throw in dir: " + d + " loc " + memories[i].robotLoc);
                    break;
                }else if(memories[i].type == UnitType.CAT && dSq <= 36 && Utils.isAlignedWithTolerance(currentLocation, memories[i].robotLoc, 1)){
                    Direction d = currentLocation.directionTo(memories[i].robotLoc);
                    if(d.equals(Direction.CENTER)) continue;
                    if(dSq >= distances[d.ordinal()] && distances[d.ordinal()] != -1) continue;
                    scores[d.ordinal()] = Constants.THROWING_SCORES.CAT;
                    break;
                    ///System.out.println("Cat could throw in dir: " + d+ " loc " + memories[i].robotLoc);
                }else if(memories[i].type == UnitType.BABY_RAT && dSq<=16 && memories[i].friend == false && Utils.isAlignedWithTolerance(currentLocation, memories[i].robotLoc, 0)){
                    Direction d = currentLocation.directionTo(memories[i].robotLoc);
                    if(d.equals(Direction.CENTER)) continue;
                    if(dSq >= distances[d.ordinal()] && distances[d.ordinal()] != -1) continue;
                    scores[d.ordinal()] = Constants.THROWING_SCORES.ENEMY_RAT;
                    ///System.out.println("Baby rat could throw in dir: " + d+ " loc " + memories[i].robotLoc);
                }else if(memories[i].type == UnitType.BABY_RAT && dSq<=16 && memories[i].friend == true && Utils.isAlignedWithTolerance(currentLocation, memories[i].robotLoc, 0)){
                    Direction d = currentLocation.directionTo(memories[i].robotLoc);
                    if(d.equals(Direction.CENTER)) continue;
                    if(dSq >= distances[d.ordinal()] && distances[d.ordinal()] != -1) continue;
                    scores[d.ordinal()] = Constants.THROWING_SCORES.ALLY_RAT;
                }
            }
        }
        for(int i =0 ; i < Constants.RAT_KINGS; i++){
            if(ourRatKing[i] != null && ourRatKing[i].alive){
                int dSq = currentLocation.distanceSquaredTo(ourRatKing[i].loc);
                if(dSq <= 49 && Utils.isAlignedWithTolerance(currentLocation, memories[i].robotLoc, 1)){
                    Direction d = currentLocation.directionTo(memories[i].robotLoc);
                    if(d.equals(Direction.CENTER)) continue; 
                    if(dSq >= distances[d.ordinal()] && distances[d.ordinal()] != -1) continue;
                    scores[d.ordinal()] += Constants.THROWING_SCORES.ALLY_KING;
                }
            }
        }
        int bestScore = Integer.MIN_VALUE;
        int dOrd = -1;
        for(int i =0; i < scores.length; i++){
            //System.out.println("Direction: " + ALL_DIRECTIONS[i] + " ordinal: " + ALL_DIRECTIONS[i].ordinal() + " SCORE: " + scores[i]);
            if(dOrd == -1 || scores[i]>bestScore){
                dOrd=i;
                bestScore = scores[i];
            }
        }
        if(outOfTime ||bestScore >= Constants.THROWING_SCORES.THROWN_THRESHOLD){
            //System.out.println("Chosen direction: " + ALL_DIRECTIONS[dOrd]);
            return ALL_DIRECTIONS[dOrd];
        }
        //System.out.println("No direction chosen");
        return null;
    }

    public void tick() throws battlecode.common.GameActionException {
        memoryCheckedEmptyThisRound = 0;
        int ROUND_NUM = rc.getRoundNum();
        MapLocation dearestKing = nearestKing();
        canBreakDirt = rc.getAllCheese() > Constants.MINE_DIRT_THRESHHOLD;
        int currentDefenceDist = -1;
        Message[] messages = rc.readSqueaks(rc.getRoundNum() - 1);
        boolean goingToCritical = false;
        int friends = 0;
        boolean responding = false;
        for (int i = 0; i < Math.min(messages.length, Constants.MAX_MESSAGES_READ); i++) {
            friends += 1;
            MapLocation source = messages[i].getSource();
            if (!dearestKing.equals(source)) {
                addMem(ROUND_NUM, source, UnitType.BABY_RAT, true);
            }
            ReportInfo.DecodedObject bob = ReportInfo.decode(messages[i].getBytes());
            switch (bob.type) {
                case 2: // Enemy rat
                    addMem(ROUND_NUM, bob.loc, UnitType.BABY_RAT, false);
                    break;
                case 3: // enemy rat king
                    addMem(ROUND_NUM, bob.loc, UnitType.RAT_KING, false);
                    break;
                case 4: // cat
                    addMem(ROUND_NUM, bob.loc, UnitType.CAT, false);
                    break;
                case 5: // Spawn new rat king
                    criticalLoc = source;
                    rSTATE = Constants.BABY_STATES.CRITICAL;
                    goingToCritical = true;
                    break;
                default: // irrelevant
                    break;
            }
            int dist = currentLocation.distanceSquaredTo(bob.loc);
            if ((bob.type == 3 || (bob.type == 2 && rSTATE == Constants.BABY_STATES.SCOUT)) && canGoStraight(currentLocation, bob.loc, canBreakDirt)==-1
                    && (currentDefenceDist == -1 || dist < currentDefenceDist)) {
                targLoc = bob.loc;
                currentDefenceDist = dist;
                responding = true;
            }
        }
        if (dir == Direction.CENTER) {
            dir = Direction.NORTH;
        }
        attemptRatKing(goingToCritical,friends);
        updateSharedInformation();
        MapInfo[] mapInfos = rc.senseNearbyMapInfos(UnitType.BABY_RAT.visionConeRadiusSquared);
        handleMap(mapInfos, 99999);
        int rawCheese = rc.getRawCheese();
        boolean enemyInSight = false;
        int enemies = 0;
        if(rSTATE != Constants.BABY_STATES.CRITICAL){
            RobotInfo[] nearbyBots = rc.senseNearbyRobots();
            int nearestEnemyDist = Integer.MAX_VALUE;
            currentLocation = rc.getLocation();
            for (RobotInfo bot : nearbyBots) {
                if (bot.type == UnitType.CAT) {
                    int dist = currentLocation.distanceSquaredTo(bot.location);
                    if (dist <= nearestEnemyDist && canGoStraight(currentLocation, bot.location, canBreakDirt)==-1) {
                        rSTATE = Constants.BABY_STATES.CAT;
                        nearestEnemyInfo = bot;
                        nearestEnemyDist = dist;
                        timeInCatState = 0;
                    }
                    addMem(ROUND_NUM, bot.location, bot.getType(), false);
                    enemyInSight = true;
                } else if (bot.team != myTeam) {
                    int dist = currentLocation.distanceSquaredTo(bot.location);
                    // Enemy
                    if ( 
                        (dist <= 2 || //adjacent
                        (
                            dist < nearestEnemyDist && (rSTATE != Constants.BABY_STATES.REPORT) && 
                            bot.health <= rc.getHealth() + Constants.chaseHealthThreshold
                        )) && canGoStraight(currentLocation, bot.location, true) ==-1
                    ) {
                        rSTATE = Constants.BABY_STATES.ATTAK;
                        nearestEnemyInfo = bot;
                        nearestEnemyDist = (nearestEnemyInfo.getType() == UnitType.RAT_KING ? 0 : dist);
                        timeAttacking = 0;
                        enemies++;
                        // attemptAttack(nearestEnemyInfo);
                    }
                    addMem(ROUND_NUM, bot.location, bot.getType(), false);
                    enemyInSight = true;
                }else{
                    friends +=1;
                }
            }

            if (rSTATE != Constants.BABY_STATES.ATTAK){
                if (dearestKing.distanceSquaredTo(currentLocation) <= GameConstants.CHEESE_TRANSFER_RADIUS_SQUARED) {
                    if (rc.canTurn(currentLocation.directionTo(dearestKing))) {
                        rc.turn(currentLocation.directionTo(dearestKing));
                    }
                    if (rc.canTransferCheese(dearestKing, rawCheese)) {
                        rc.transferCheese(dearestKing, rawCheese);
                        rSTATE = Constants.BABY_STATES.SCOUT;
                        rawCheese = 0;
                    }
                }
                if (rawCheese >= Constants.MAX_RAW_CHEESE
                        && (rSTATE == Constants.BABY_STATES.SCOUT || rc.getAllCheese() <= Constants.RAT_SAFETY_THRESHOLD)) {
                    rSTATE = Constants.BABY_STATES.RETURN;
                }
                int maxPickAmount = Constants.MAX_RAW_CHEESE - rawCheese;
                for (MapInfo mapInfo : mapInfos) {
                    MapLocation theLoc = mapInfo.getMapLocation();
                    if (maxPickAmount > 0 && mapInfo.getCheeseAmount() > 0) {
                        // collect cheese
                        if (rc.canPickUpCheese(theLoc)) {
                            int toPick = Math.min(maxPickAmount, mapInfo.getCheeseAmount());
                            rc.pickUpCheese(theLoc, toPick);
                            maxPickAmount -= mapInfo.getCheeseAmount();
                            rawCheese += toPick;
                        } else if (canGoStraight(currentLocation, theLoc, canBreakDirt)==-1) {
                            int a = theLoc.distanceSquaredTo(currentLocation);
                            if (cheeseDistSq == -1 || a < cheeseDistSq) {
                                cheeseTarget = theLoc;
                                cheeseDistSq = a;
                                rSTATE = Constants.BABY_STATES.MINE;
                            }
                        }
                    }
                    if (mapInfo.hasCheeseMine()) {
                        // CHEESE MINE!!!!!!!!!!!!!!!!!!
                        boolean exists = false;
                        if (mineI >= 10) {
                            exists = true;
                        } else {
                            for (int i = 0; i < mineI; i++) {
                                if (mines[i].equals(theLoc)) {
                                    exists = true;
                                    break;
                                }
                            }
                        }
                        for (int i = 0; i < reportI; i++) {
                            if (reports[i].type == 1 && reports[i].loc.equals(theLoc)) {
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
                            } else {
                            }
                        }
                    }
                }
            }
            if (rSTATE != Constants.BABY_STATES.ATTAK && rawCheese >= Constants.MAX_RAW_CHEESE) {
                // switch to return state
                cheeseDistSq = -1;
                rSTATE = Constants.BABY_STATES.RETURN;
            }
        }
        if(rc.getCarrying() != null){
            // do something
            carryingFor +=1;
            Direction d = goodThrowDir(ROUND_NUM, carryingFor >= GameConstants.MAX_CARRY_DURATION-2);
            if(d != null){
                boolean isGood = false;
                boolean shouldTurn = false;
                if(!dir.equals(d)){
                    if(rc.canTurn()){
                        shouldTurn = true;
                        isGood = true;
                    }
                }else{
                    isGood = true;
                }
                if(isGood){
                    if(shouldTurn && rc.canTurn(d)){
                        rc.turn(d);
                        dir = d;
                    }
                    if(rc.canThrowRat()){
                        rc.throwRat();
                        //System.out.println("Thrown rat!");
                    }
                }
            }
        }

        switch (rSTATE) {
            case Constants.BABY_STATES.SCOUT:
                moveToTarget(targLoc);
                timeSpentScouting += 1;
                if (timeSpentScouting >= Constants.SCOUT_TARGET_RESET_TIME
                        || currentLocation.distanceSquaredTo(targLoc) <= Constants.SCOUT_TARGET_RESET_LOC) {
                    timeSpentScouting = 0;
                    setTarget();
                }
                if (rawCheese > 0) {
                    rSTATE = Constants.BABY_STATES.RETURN;
                }
                if(reportI > 0){
                    rSTATE = Constants.BABY_STATES.REPORT;
                }
                break;

            case Constants.BABY_STATES.MINE:
                moveToTarget(cheeseTarget);
                if (rc.canSenseLocation(cheeseTarget)) {
                    MapInfo a = rc.senseMapInfo(cheeseTarget);
                    if (a.getCheeseAmount() == 0 || rawCheese + a.getCheeseAmount() > Constants.MAX_RAW_CHEESE) {
                        cheeseDistSq = -1;
                        rSTATE = Constants.BABY_STATES.SCOUT;
                        setTarget();
                    }
                    if (rc.canPickUpCheese(cheeseTarget)) {
                        int maxPickAmount = Constants.MAX_RAW_CHEESE - rawCheese;
                        rc.pickUpCheese(cheeseTarget, Math.min(maxPickAmount, a.getCheeseAmount()));
                        cheeseDistSq = -1;
                        rSTATE = Constants.BABY_STATES.RETURN;
                        rawCheese = rc.getRawCheese();
                    }
                }
                break;

            case Constants.BABY_STATES.RETURN:
                moveToTarget(dearestKing);
                break;

            case Constants.BABY_STATES.CAT:
                timeInCatState += 1;
                if (timeInCatState >= Constants.MAX_TIME_IN_CAT_STATE) {
                    timeInCatState = 0;
                    lastCatSighting = 0;
                    rSTATE = Constants.BABY_STATES.SCOUT;
                } else if (nearestEnemyInfo != null) {
                    MapLocation catLoc = Utils.closestCell2x2(nearestEnemyInfo.location, currentLocation);
                    Direction catFacingDir = nearestEnemyInfo.direction; // Where cat is looking
                    Direction dirFromCatToMe = catLoc.directionTo(currentLocation); // Where we are relative to cat

                    // 1. Calculate angles in degrees using atan2(deltaY, deltaX)
                    double catFacingAngle = Math
                            .toDegrees(Math.atan2(catFacingDir.getDeltaY(), catFacingDir.getDeltaX()));
                    double angleToMe = Math
                            .toDegrees(Math.atan2(dirFromCatToMe.getDeltaY(), dirFromCatToMe.getDeltaX()));

                    // 2. Calculate the smallest difference between the two angles (0 to 180)
                    double angleDiff = Math.abs(catFacingAngle - angleToMe);
                    if (angleDiff > 180) {
                        angleDiff = 360 - angleDiff;
                    }

                    // 3. Check if we are inside the cone
                    boolean isInVisionCone = false;

                    // Must be close enough AND within the angle spread
                    // We divide visionConeAngle by 2 because the cone spreads left and right from
                    // center
                    int distance = catLoc.distanceSquaredTo(currentLocation);
                    if (distance <= UnitType.CAT.visionConeRadiusSquared) {
                        if (angleDiff <= (UnitType.CAT.visionConeAngle / 2.0)) {
                            isInVisionCone = true;
                        }
                    }

                    // 4. React
                    if (isInVisionCone) {
                        // We are SEEN: Run away!
                        //if adjacent, screw this we're cooked might as well attack.
                        //if not adjacent, run
                        if (rc.canAttack(catLoc)) {
                            rc.attack(catLoc);
                        }else{
                            moveOrDig(dirFromCatToMe);
                        }
                    } else {
                        // We are HIDDEN. If close, attack, else still run away
                        if(distance <=Constants.CAT_CHASE_DISTANCE){
                            moveToTarget(catLoc);
                            if (rc.canAttack(catLoc)) {
                                rc.attack(catLoc);
                            }
                        }else{
                            //stay away
                            moveOrDig(dirFromCatToMe);
                        }
                    }

                    lastCatSighting = 0;

                } else {
                    // Lost track of cat
                    lastCatSighting += 1;
                    if (lastCatSighting >= Constants.SCOUT_CAT_LURE) {
                        lastCatSighting = 0;
                        rSTATE = Constants.BABY_STATES.SCOUT;
                    }
                }
                break;

            case Constants.BABY_STATES.ATTAK:
                timeAttacking += 1;    
                if (timeAttacking > Constants.MAX_ATTACK_TIME || nearestEnemyInfo == null) {
                    timeAttacking = 0;
                    rSTATE = Constants.BABY_STATES.SCOUT;
                    setTarget();
                    break;
                }
                if(enemies > friends + 3){
                    Direction runDir = nearestEnemyInfo.location.directionTo(currentLocation);
                    moveOrDig(runDir);
                }
                runAttackSequence(ROUND_NUM);

                break;
            case Constants.BABY_STATES.REPORT:
                moveToTarget(dearestKing);
                if (dearestKing.distanceSquaredTo(currentLocation) <= 9
                        && reportI != 0) {
                    reportI -= 1;
                    int a = reports[reportI].encode();
                    rc.squeak(a);
                } else if (reportI == 0) {
                    rSTATE = Constants.BABY_STATES.SCOUT;
                }
                break;
            case Constants.BABY_STATES.CRITICAL:
                if(criticalLoc != null)
                    moveToTarget(criticalLoc);
                break;
        }

        // report to world
        if(rSTATE != Constants.BABY_STATES.CRITICAL){
            if (enemyInSight && nearestEnemyInfo != null) {
                ReportInfo r = new ReportInfo();
                r.loc = nearestEnemyInfo.location;
                switch (nearestEnemyInfo.type) {
                    case UnitType.CAT:
                        r.type = 4;
                        break;
                    case UnitType.BABY_RAT:
                        r.type = 2;
                        break;
                    case UnitType.RAT_KING:
                        r.type = 3;
                        break;
                }
                rc.squeak(r.encode());
            }else if(responding){
                rc.squeak(0);
            }
        }

        if (rc.canTurn() && dir != Direction.CENTER)
            rc.turn(dir);

        if(Constants.LOG_LINES){
            try{
                rc.setIndicatorString("Current location: " + currentLocation + " State: " + Log.getBotState(rSTATE) + ". Nearest King at: " + dearestKing + " known mines: " + Integer.toString(mineI) + " reports: " + reportI + " targloc " + targLoc);
                if (rSTATE == Constants.BABY_STATES.ATTAK || rSTATE == Constants.BABY_STATES.CAT) {
                    rc.setIndicatorLine(currentLocation, nearestEnemyInfo.location, 255, 0, 0);
                } else if (rSTATE == Constants.BABY_STATES.MINE) {
                    rc.setIndicatorLine(currentLocation, cheeseTarget, 255, 255, 0);
                } else if (rSTATE == Constants.BABY_STATES.REPORT || rSTATE == Constants.BABY_STATES.RETURN) {
                    rc.setIndicatorLine(currentLocation, dearestKing, 0, 255, 0);
                } else {
                    rc.setIndicatorLine(currentLocation, targLoc, 0, 0, 255);
                }
            }catch(Exception e){
                //do nothing (we don't care if this is off)
            }
        }
    }

}
