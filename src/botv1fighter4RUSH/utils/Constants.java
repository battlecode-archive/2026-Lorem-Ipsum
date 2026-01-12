package botv1fighter4RUSH.utils;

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

    public static final int MAX_SPAWNED_RATS = 30;
    public static final byte ALLOW_BUILD = 50;
    public static final int MINIMUM_TO_BUILD_COEFFICIENT = 4;
    public static class tileStates{
        public static final byte UNKNOWN = 0;
        public static final byte PASSABLE = 1;
        public static final byte WALL = 2;
        public static final byte DIRT = 3;
    }
    public static final byte MAX_RAW_CHEESE = 40;
    public static class BABY_STATES{
        public static final byte SCOUT = 0;
        public static final byte MINE = 1;
        public static final byte RETURN = 2;
        public static final byte CAT = 3; 
        public static final byte REPORT = 4;
        public static final byte ATTAK = 5;
    }

    public static final byte MAX_RANDOM_SEARCH = 50;
    public static final byte MAX_REPORTS = 50;

    public static final byte REPORT_BIT_SIZE = 18;
    public static final byte RAT_KINGS = 5;
    public static final int RAT_KING_SPAWN_CHEESE = 350;
    public  static final byte RAT_KING_BIT_SIZE = 12;

    public static final byte SCOUT_CAT_LURE = 10;
    public static final byte SCOUT_BORDER_DIST = 5;
    public static final byte SCOUT_TARGET_RESET_TIME = 80;
    public static final byte SCOUT_TARGET_RESET_LOC = 5;

    public static final float SCOUT_PROB = (float) 0;
    public static final float MINE_PROB = (float) 0;
    //soldier probability is whatever is left

    public static final float SOLDIER_AGRESSIVENESS = (float) 1.0; //chances of soldier rushing enemy king versus staying and protecting home king. 
    public static final int MAX_ATTACK_TIME = 5;
    public static final int SOLDIER_DEFENSE_DIST = 10;

    public static final boolean LOG_STATE_CHANGE = false;
    public static final boolean LOG_WARN = false;
    public static final boolean LOG_INFO = false;

    public static final int CAT_LURE_DIST = 50;

    public static final int SPAWN_NEWKING = 1800;
    public static final int MAX_CHEESE_PER_ATTACK = 16; 
}
