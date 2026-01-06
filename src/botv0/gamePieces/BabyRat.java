package botv0.gamePieces;


import battlecode.common.Direction;
import battlecode.common.GameActionException;
import battlecode.common.MapLocation;
import botv0.utils.Constants;
import botv0.utils.Utils;

public class BabyRat extends GamePiece {
    public int rSTATE = 0;
    public MapLocation ourRatKing;


    public byte[] tileState;

    public BabyRat(battlecode.common.RobotController rc) throws GameActionException{
        super(rc);
        int a = rc.getMapWidth() * rc.getMapHeight();
        tileState = new byte[a];
        ourRatKing = new MapLocation(rc.readSharedArray(0), rc.readSharedArray(1));
    }

    public void updateMap() throws GameActionException {
        for (MapLocation loc : rc.getAllLocationsWithinRadiusSquared(currentLocation, rc.getType().visionConeRadiusSquared)) {
            int i = Utils.idx(loc.x, loc.y, rc.getMapHeight());
            if (rc.canSenseLocation(loc)) {
                if (rc.senseMapInfo(loc).isDirt() || rc.senseMapInfo(loc).isWall()/*NEED SOMETHING HERE TO CHECK IF WALL OR DIRT */) {
                    tileState[i] = Constants.BLOCKED;
                } else {
                    tileState[i] = Constants.PASSABLE;
                }
            }
        }
    }

    public void moveScout() throws GameActionException {
        for (Direction d : Constants.CARDINALS) {
            MapLocation next = currentLocation.add(d);
            if (!Utils.inBounds(next.x, next.y, mapHeight, mapWidth)) continue;
            int idx = Utils.idx(next.x, next.y, mapHeight);
            if (tileState[idx] == Constants.UNKNOWN && rc.canMove(d)) {
                rc.move(d);
                currentLocation = currentLocation.add(d);
                dir = d;
                return;
            }
        }
        for (Direction d : Constants.CARDINALS) {
            MapLocation next = currentLocation.add(d);
            if (!Utils.inBounds(next.x, next.y, mapHeight, mapWidth)) continue;
            int idx = Utils.idx(next.x, next.y, mapHeight);
            if (tileState[idx] == Constants.PASSABLE && rc.canMove(d)) {
                rc.move(d);
                currentLocation = currentLocation.add(d);
                dir = d;
                return;
            }
        }
        rc.turn(dir);

        //move to any valid location
        // fallback: all neighbors blocked or off-map
        for (Direction d : Constants.CARDINALS) {
            MapLocation next = currentLocation.add(d);
            if (!Utils.inBounds(next.x, next.y, mapHeight, mapWidth)) continue;
            if (rc.canMove(d)) {
                rc.move(d);
                currentLocation = currentLocation.add(d);
                dir = d;
                return;
            }
        }
    }

    public void moveCheese(MapLocation target) throws GameActionException{
        Direction e = currentLocation.directionTo(target);
        if(rc.canMove(e)){
            rc.move(e);
            currentLocation = currentLocation.add(e);
            dir = e;
            rc.turn(e);
        }   
    }

    public void moveToTarget(MapLocation target) throws GameActionException {
        if (currentLocation.equals(target)) return;

        // First, try to move directly toward the target
        Direction dir = currentLocation.directionTo(target);
        if (rc.canMove(dir)) {
            rc.move(dir);
            currentLocation = currentLocation.add(dir);
            this.dir = dir;
            return;
        }

        // If blocked, try simple Bug-like fallback: check nearby cardinal directions
        Direction[] tryDirs = {
            dir,
            dir.rotateLeft(),
            dir.rotateRight(),
            dir.rotateLeft().rotateLeft(),
            dir.rotateRight().rotateRight()
        };

        for (Direction d : tryDirs) {
            MapLocation next = currentLocation.add(d);
            if (!Utils.inBounds(next.x, next.y, mapHeight, mapWidth)) continue;
            int idx = Utils.idx(next.x, next.y, mapHeight);
            if (tileState[idx] != Constants.BLOCKED && rc.canMove(d)) {
                rc.move(d);
                currentLocation = currentLocation.add(d);
                this.dir = d;
                rc.turn(dir);
                return;
            }
        }

        // If still blocked, pick any adjacent passable tile (to avoid getting stuck)
        for (Direction d : Constants.CARDINALS) {
            MapLocation next = currentLocation.add(d);
            if (!Utils.inBounds(next.x, next.y, mapHeight, mapWidth)) continue;
            int idx = Utils.idx(next.x, next.y, mapHeight);
            if (tileState[idx] == Constants.PASSABLE && rc.canMove(d)) {
                rc.move(d);
                currentLocation = currentLocation.add(d);
                this.dir = d;
                rc.turn(dir);
                return;
            }
        }
    }
}
