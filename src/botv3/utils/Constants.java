package botv3.utils;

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


    public static class tileStates{
        public static final byte UNKNOWN = 0;
        public static final byte PASSABLE = 1;
        public static final byte WALL = 2;
        public static final byte DIRT = 3;
    }

    public static class BABY_STATES{
        public static final byte SCOUT = 0;
        public static final byte MINE = 1;
        public static final byte RETURN = 2;
        public static final byte CAT = 3; 
        public static final byte REPORT = 4;
        public static final byte ATTAK = 5;
    }
    public static final int START_CHEESE = 2500;

    public static final byte MAX_REPORTS = 50;
    public static final byte REPORT_BIT_SIZE = 18;
    public  static final byte RAT_KING_BIT_SIZE = 14;
    public static final boolean LOG_STATE_CHANGE = false;
    public static final boolean LOG_WARN = true;
    public static final boolean LOG_INFO = false;
    public static final boolean LOG_VISUALS = true;

    //////////////////// TUNE BELOW ///////////////////////////
    public static int RAT_SAFETY_THRESHOLD = 700;
    public static int MINE_DIRT_THRESHHOLD = 250;
    public static int BASE_BUILD_RAT = 50;
    public static int PANIC_BUILD_RAT = 30;
    public static int DIRT_CHEAP_RAT = 10;
    public static int MINE_BONUS = 0; //How much to add to max cost per mine
    public static int BONUS_PER_X_CHEESE = 10; //How much bonus per X cheese
    public static int CHEESE_PER_BONUS = 200; //How much cheese before bonus is applies 
    public static int MINE_RADIUS = 900;
    public static int MAX_MINES = 30;

    public static int MAX_RAW_CHEESE = 100;

    public static final int RAT_KING_MIN_BANK = 1000; //Min cheese
    public static final int RAT_KING_BUFFER_PER_EXISTING = 800; //Extra buffer per existing king
    public static final int MINES_TO_SUPPORT_KING = 1; //Mines necessary per king
    public static final int RAT_KING_MIN_POP_COST = 0; //Minimum cost of rat (measuring population) to evolve
    public static final byte RAT_KINGS = 3; //amount of max supported rat kings
    public static int SPAWN_NEWKING = 1000; //Round num
    public static int RAT_KING_MOVE_DIST = 100; //Distance (squared) that a rat king will move to a cheese mine
    public static int RAT_KING_CRITICAL_THRESHOLD = 100; //health for a rat king to be considered critical. 

    public static int SCOUT_CAT_LURE = 10;
    public static int SCOUT_BORDER_DIST = 5;
    public static int SCOUT_TARGET_RESET_TIME = 80;
    public static int SCOUT_TARGET_RESET_LOC = 5;

    public static int MAX_ATTACK_TIME = 1;

    public static int CAT_LURE_DIST = 50;
    public static int MAX_TIME_IN_CAT_STATE = 5;

    public static int MAX_CHEESE_PER_ATTACK = 16; 

    /**
     * Call this function at the very start of your RobotPlayer.run()
     * It looks for System Properties passed by the Python tuner.
     */
    public static void load() {
        try {
            // We use a helper to keep code clean and handle missing flags nicely
            RAT_SAFETY_THRESHOLD = getInt("bc.tune.ratSafety", RAT_SAFETY_THRESHOLD);
            MINE_DIRT_THRESHHOLD = getInt("bc.tune.mineDirt", MINE_DIRT_THRESHHOLD);
            MAX_RAW_CHEESE = getInt("bc.tune.maxRawCheese", MAX_RAW_CHEESE);

            SCOUT_CAT_LURE = getInt("bc.tune.scoutCatLure", SCOUT_CAT_LURE);
            SCOUT_BORDER_DIST = getInt("bc.tune.scoutBorder", SCOUT_BORDER_DIST);
            SCOUT_TARGET_RESET_TIME = getInt("bc.tune.scoutResetTime", SCOUT_TARGET_RESET_TIME);
            SCOUT_TARGET_RESET_LOC = getInt("bc.tune.scoutResetLoc", SCOUT_TARGET_RESET_LOC);
            
            MAX_ATTACK_TIME = getInt("bc.tune.maxAttackTime", MAX_ATTACK_TIME);
            CAT_LURE_DIST = getInt("bc.tune.catLureDist", CAT_LURE_DIST);
            SPAWN_NEWKING = getInt("bc.tune.spawnNewKing", SPAWN_NEWKING);
            MAX_CHEESE_PER_ATTACK = getInt("bc.tune.maxCheeseAttack", MAX_CHEESE_PER_ATTACK);

            // Optional: Print to console so you can verify in match logs that it worked
            System.out.println("Tuner Loaded.");
            
        } catch (Exception e) {
            System.out.println("Tuner failed to load. Using defaults.");
            e.printStackTrace();
        }
    }

    private static int getInt(String key, int defaultValue) {
        String val = System.getProperty(key);
        if (val == null) return defaultValue;
        try {
            // Parse as double first then cast to int, just in case Python sends "50.0"
            return (int) Double.parseDouble(val);
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }
}
