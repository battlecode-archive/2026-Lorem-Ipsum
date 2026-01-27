package botv4unknown.utils;

public class Log {
    public static String getBotState(int state){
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
            case Constants.BABY_STATES.CRITICAL:
                return "Critical";
            default:
                return "Unknown";
        }
    }
}
