package botv3BAD.utils;

import battlecode.common.MapLocation;
import battlecode.common.UnitType;

public class Memory {
    public MapLocation robotLoc;
    public UnitType type;
    public boolean friend = false;
    public int round;
    /*public boolean isStale(int roundNum){
        switch(type){
            case UnitType.CAT:
                if(roundNum - round >= Constants.CAT_STALE_MEMORY){
                    return true;
                }
                break;
            case UnitType.RAT_KING:
                if(roundNum - round >= Constants.KING_STALE_MEMORY){
                    return true;
                }
                break;
            case UnitType.BABY_RAT:
                if(roundNum - round >= Constants.RAT_STALE_MEMORY){
                    return true;
                }
                break;
        }
        return false;
    }*/
}
