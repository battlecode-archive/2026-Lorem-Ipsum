package botv1fighter3.utils;

import battlecode.common.Direction;
import battlecode.common.MapLocation;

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
    public static MapLocation closestCellx3(MapLocation center, MapLocation target) {
        int bestDx = 0, bestDy = 0;
        int bestDist = Integer.MAX_VALUE;

        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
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

        return new MapLocation(center.x + bestDx, center.y + bestDy);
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


}