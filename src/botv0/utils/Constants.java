package botv0.utils;

import battlecode.common.Direction;

public class Constants {
    public static final Direction[] directions = {
        Direction.NORTH,
        Direction.NORTHEAST,
        Direction.EAST,
        Direction.SOUTHEAST,
        Direction.SOUTH,
        Direction.SOUTHWEST,
        Direction.WEST,
        Direction.NORTHWEST,
    };
    public static final Direction[] CARDINALS = {
        Direction.NORTH,
        Direction.EAST,
        Direction.SOUTH,
        Direction.WEST,
    };

    public static final int MAX_SPAWNED_RATS = 10;
    public static final byte UNKNOWN = 0;
    public static final byte PASSABLE = 1;
    public static final byte BLOCKED = 2;

    public static class BABY_STATES{
        public static final byte SCOUT = 0;
        public static final byte MINE = 1;
        public static final byte RETURN = 2;
    }
}
