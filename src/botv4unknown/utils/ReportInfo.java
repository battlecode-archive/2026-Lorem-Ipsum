package botv4unknown.utils;

import battlecode.common.MapLocation;

public class ReportInfo {
    public int type; // 0 = null, 1 = min, 2 = rat enemy, 3 = enemy rat king, 4 = cat, 5 = spawn new king, 
    public MapLocation loc;

    public int encode() {
        int value = 0;

        value |= (type & 0b111);                // bits 0–2  (3 bits)
        value |= (loc.x & 0b111111) << 3;       // bits 3–8  (6 bits)
        value |= (loc.y & 0b111111) << 9;       // bits 9–14 (6 bits)

        return value;
    }

    public static DecodedObject decode(int value) {
        int type = value & 0b111;
        int x    = (value >> 3) & 0b111111;
        int y    = (value >> 9) & 0b111111;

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