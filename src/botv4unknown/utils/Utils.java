package botv4unknown.utils;

import java.util.Arrays;

import battlecode.common.Direction;
import battlecode.common.GameActionException;
import battlecode.common.MapLocation;
import battlecode.common.RobotController;
import battlecode.common.RobotInfo;
import battlecode.common.Team;
import battlecode.common.UnitType;

public class Utils {
    public static int idx(int x, int y, int mapHeight) {
        return x * mapHeight + y;
    }
    public static boolean inBounds(int x, int y, int mapHeight, int mapWidth){
        return x >= 0 && y >= 0 && x < mapWidth && y < mapHeight;
    }
    public static int turnDistance(Direction a, Direction b) {
        int diff = Math.abs(a.ordinal() - b.ordinal());
        return Math.min(diff, 4 - diff);
    }
    public static boolean isAdjacentToRatKing(MapLocation me, MapLocation ratKingCenter) {
        int dx = Math.abs(me.x - ratKingCenter.x);
        int dy = Math.abs(me.y - ratKingCenter.y);

        // Adjacent to a 3x3 centered at ratKingCenter
        return Math.max(dx, dy) == 2;
    }
    public static MapLocation closestCell3x3(MapLocation center, MapLocation target) {
        MapLocation best = null;
        int bestDist = Integer.MAX_VALUE;

        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {

                // Exclude the center tile
                if (dx == 0 && dy == 0) continue;

                // Optional: ensure it's on the perimeter only
                // if (Math.abs(dx) != 1 && Math.abs(dy) != 1) continue;

                MapLocation loc = new MapLocation(center.x + dx, center.y + dy);

                int dist = loc.distanceSquaredTo(target);
                if (dist < bestDist) {
                    bestDist = dist;
                    best = loc;
                }
            }
        }

        return best;
    }

    public static MapLocation closestCell2x2(MapLocation bottomLeft, MapLocation target) {
        int bestDx = 0, bestDy = 0;
        int bestDist = Integer.MAX_VALUE;

        for (int dx = 0; dx <= 1; dx++) {
            for (int dy = 0; dy <= 1; dy++) {
                int x = bottomLeft.x + dx;
                int y = bottomLeft.y + dy;

                int dist = (x - target.x) * (x - target.x)
                        + (y - target.y) * (y - target.y);

                if (dist < bestDist) {
                    bestDist = dist;
                    bestDx = dx;
                    bestDy = dy;
                }
            }
        }

        return new MapLocation(bottomLeft.x + bestDx,
                            bottomLeft.y + bestDy);
    }
    
    public static MapLocation closestCell5x5(MapLocation center, MapLocation target) {
        int bestDx = 0, bestDy = 0;
        int bestDist = Integer.MAX_VALUE;

        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -2; dy <= 2; dy++) {
                int x = center.x + dx;
                int y = center.y + dy;

                int dist = (x - target.x) * (x - target.x)
                        + (y - target.y) * (y - target.y);

                if (dist < bestDist) {
                    bestDist = dist;
                    bestDx = dx;
                    bestDy = dy;
                }
            }
        }

        return new MapLocation(center.x + bestDx,
                            center.y + bestDy);
    }

    public static RobotInfo[] filterThreats(RobotInfo[] nearby, Team myTeam) {
        RobotInfo[] threats = new RobotInfo[nearby.length];
        int cnt = 0;
        for (RobotInfo r : nearby) {
            if (r.team != myTeam) {
                threats[cnt++] = r;
            }
        }
        return Arrays.copyOf(threats, cnt);
    }

    public static MapLocation[] leadingEdge3x3(MapLocation center, Direction d) {
        int dx = d.dx, dy = d.dy;

        if (dx == 0 && dy == 0) return new MapLocation[0];

        if (dx != 0 && dy != 0) {
            // Diagonal → 3 tiles on corner edge
            return new MapLocation[]{
                new MapLocation(center.x + dx, center.y + dy),
                new MapLocation(center.x + dx, center.y),
                new MapLocation(center.x, center.y + dy)
            };
        }

        if (dx != 0) {
            // Horizontal
            return new MapLocation[]{
                new MapLocation(center.x + dx, center.y - 1),
                new MapLocation(center.x + dx, center.y),
                new MapLocation(center.x + dx, center.y + 1)
            };
        }

        // Vertical
        return new MapLocation[]{
            new MapLocation(center.x - 1, center.y + dy),
            new MapLocation(center.x,     center.y + dy),
            new MapLocation(center.x + 1, center.y + dy)
        };
    }
    public static MapLocation blockingDirt3x3(
        RobotController rc,
        Direction escape) throws GameActionException {

        MapLocation me = rc.getLocation();
        MapLocation[] edge = leadingEdge3x3(me, escape);

        for (MapLocation loc : edge) {
            if (!rc.onTheMap(loc)) return loc; // map edge blocks
            if (rc.canRemoveDirt(loc)) return loc;
        }
        return null;
    }

    public static boolean shouldDig3x3(
        RobotController rc,
        Direction escape,
        RobotInfo[] threats) throws GameActionException {

        MapLocation me = rc.getLocation();
        MapLocation after = me.add(escape);

        int before = 0, future = 0;
        for (RobotInfo e : threats) {
            int w = (e.type == UnitType.CAT) ? 4 : 1;
            before += w * me.distanceSquaredTo(e.location);
            future += w * after.distanceSquaredTo(e.location);
        }
        return future > before;
    }

    static public int calculateCheeseNeeded(int damage){
        return (int)Math.floor(Math.pow(damage-11,2)) + 1;
    }

    public static boolean isAlignedWithTolerance(MapLocation a, MapLocation b, int tolerance) {
        // 1. Calculate raw differences
        int dx = a.x - b.x;
        int dy = a.y - b.y;

        // 2. Fast absolute value (cheaper than Math.abs in strict bytecode counting)
        if (dx < 0) dx = -dx;
        if (dy < 0) dy = -dy;

        // 3. Check Vertical (dx is small) OR Horizontal (dy is small)
        if (dx <= tolerance || dy <= tolerance) {
            return true;
        }

        // 4. Check Diagonal (difference between width and height is small)
        // We do the subtraction, then check if result is within [-tolerance, tolerance]
        int diff = dx - dy;
        return diff >= -tolerance && diff <= tolerance;
    }

}