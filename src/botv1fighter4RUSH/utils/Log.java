package botv1fighter4RUSH.utils;

public class Log {
    private static String getBotType(int type){
        switch(type){
            case 0:
                return "Scout";
            case 1:
                return "Miner";
            case 2:
                return "Soldier";
            default:
                return "Unknown";
        }
    }
    private static String getBotState(int state){
        switch(state){
            case Constants.BABY_STATES.CAT:
                return "Cat";
            case Constants.BABY_STATES.ATTAK:
                return "Attack";

            case Constants.BABY_STATES.MINE:
                return "Mine";

            case Constants.BABY_STATES.REPORT:
                return "Report";

            case Constants.BABY_STATES.RETURN:
                return "Return";

            case Constants.BABY_STATES.SCOUT:
                return "Scout";
            default:
                return "Unknown";
        }
    }

    public static void stateChange(int type, int state){
        if(!Constants.LOG_STATE_CHANGE) return;
        
        String a = Log.getBotType(type);

        String b = Log.getBotState(state);
        System.out.println("[" + a + "] State change detected. Switched to state: " + b);
    }

    public static void warn(String warning){
        if(!Constants.LOG_WARN) return;
        System.out.println("[WARNING] " + warning);
    }

    public static void info(String inf){
        if(!Constants.LOG_INFO) return;
        System.out.println("[INFO] " + inf);
    }
}
