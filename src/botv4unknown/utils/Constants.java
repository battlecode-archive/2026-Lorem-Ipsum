package botv4unknown.utils;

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

    public static class tileStates {
        public static final byte UNKNOWN = 0;
        public static final byte PASSABLE = 1;
        public static final byte WALL = 2;
        public static final byte DIRT = 3;
    }

    public static class BABY_STATES {
        public static final byte SCOUT = 0;
        public static final byte MINE = 1;
        public static final byte RETURN = 2;
        public static final byte CAT = 3;
        public static final byte REPORT = 4;
        public static final byte ATTAK = 5;
        public static final byte CRITICAL = 6;
    }

    public static final int START_CHEESE = 2500;

    public static final byte MAX_REPORTS = 50;
    public static final byte REPORT_BIT_SIZE = 15;
    public static final byte RAT_KING_BIT_SIZE = 14;
    public static final boolean LOG_LINES = true;

    //////////////////// TUNE BELOW ///////////////////////////
    public static int RAT_SAFETY_THRESHOLD = 750;
    public static int MINE_DIRT_THRESHHOLD = 250;
    public static int BASE_BUILD_RAT = 50;
    public static int EXPLORE_BUILD_RAT = 30;
    public static int PANIC_BUILD_RAT = 30;
    public static int DIRT_CHEAP_RAT = 10;
    public static int MINE_BONUS = 10; // How much to add to max cost per mine
    public static int BONUS_PER_X_CHEESE = 10; // How much bonus per X cheese
    public static int CHEESE_PER_BONUS = 100; // How much cheese before bonus is applies
    public static int MINE_RADIUS = 900;
    public static int MAX_MINES = 20;
    public static int EXTRA_BUILD = 1000;
    public static int MAX_RAW_CHEESE = 100;
    public static int MINE_SATURATION_POINT = 5;
    public static int INFINITE_BUILD = 1200;
    public static int KING_MOVEMENT_TOLERANCE = 4;//Movement tolerance before bugnav resets (especially when following kings)

    public static int chaseHealthThreshold = 10; // can be at max X amount less than enemy to chase

    public static final int RAT_KING_MIN_BANK = 500; // Min cheese
    public static final int RAT_KING_BUFFER_PER_EXISTING = 100; // Extra buffer per existing king
    public static final int MINES_TO_SUPPORT_KING = 1; // Mines necessary per king
    public static final int RAT_KING_MIN_POP_COST = 0; // Minimum cost of rat (measuring population) to evolve
    public static final byte RAT_KINGS = 5; // amount of max supported rat kings
    public static int SPAWN_NEWKING = 500; // Round num
    public static int RAT_KING_MOVE_DIST = 30; // Distance (squared) that a rat king will move to a cheese mine
    public static int RAT_KING_CRITICAL_THRESHOLD = 50; // health for a rat king to be considered critical.
    public static int MAX_MESSAGES_READ = 10;
    
    public static int CAT_CHASE_DISTANCE = 9; //dist square for rat to chase cat

    public static int ENEMY_CLEARANCE = 2;
    
    public static int SCOUT_CAT_LURE = 10;
    public static int SCOUT_BORDER_DIST = 5;
    public static int SCOUT_TARGET_RESET_TIME = 80;
    public static int SCOUT_TARGET_RESET_LOC = 5;

    public static int MAX_ATTACK_TIME = 1;

    public static int CAT_LURE_DIST = 50;
    public static int MAX_TIME_IN_CAT_STATE = 5;

    public static int MAX_CHEESE_PER_ATTACK = 16;

    public static int CAT_STALE_MEMORY = 5; // Turns before cat memory is stale
    public static int RAT_STALE_MEMORY = 0; // Turns before baby rat memory is stale
    public static int KING_STALE_MEMORY = 10; // Turns before king memory is stale

    public static int MAX_MEMORY = 20;

    public static class THROWING_SCORES{
        public static int ENEMY_RAT_KING = 9999;
        public static int CAT = 9999;
        public static int ENEMY_RAT = 40;
        public static int ALLY_RAT = -40;
        public static int ALLY_KING = -100;
        public static int THROWN_THRESHOLD = 20;
        public static int WALL = 20; 
    }

    /**
     * Call this function at the very start of your RobotPlayer.run()
     * It looks for System Properties passed by the Python tuner.
     */
    public static void load() {
    }
    /*
     * private static int getInt(String key, int defaultValue) {
     * String val = System.getProperty(key);
     * if (val == null) return defaultValue;
     * try {
     * // Parse as double first then cast to int, just in case Python sends "50.0"
     * return (int) Double.parseDouble(val);
     * } catch (NumberFormatException e) {
     * return defaultValue;
     * }
     * }
     */
}
