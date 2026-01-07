package botv0.utils;

import battlecode.common.MapLocation;

public class ReportInfo {
    public int type; //1 = mine, 2 = cat, 3 = ratking, 0 = null
    public MapLocation loc;

    public int encode() {
        int value = 0;

        value |= (type & 0b11);              // bits 0–1
        value |= (loc.x & 0b111111) << 2;    // bits 2–7
        value |= (loc.y & 0b111111) << 8;    // bits 8–13

        return value;
    }

    public static DecodedObject decode(int value) {
        int type = value & 0b11;
        int x = (value >> 2) & 0b111111;
        int y = (value >> 8) & 0b111111;

        return new DecodedObject(type, new MapLocation(x, y));
    }
    public static class DecodedObject {
        public final int type;
        public final MapLocation loc;

        public DecodedObject(int type, MapLocation loc) {
            this.type = type;
            this.loc = loc;
        }
    }
}
