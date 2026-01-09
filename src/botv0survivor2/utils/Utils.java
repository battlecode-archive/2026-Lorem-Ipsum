package botv0survivor2.utils;

import battlecode.common.Direction;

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
}