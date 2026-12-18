package com.bydassistantng.features;

/** Shared Iraqi city coordinates for the offline features (prayer, qibla). */
public final class Cities {
    private Cities() {}
    public static final String[] NAMES = {
            "بغداد", "الموصل", "البصرة", "أربيل", "الفلوجة", "الرمادي", "النجف", "كربلاء",
            "كركوك", "السليمانية", "سامراء", "الديوانية", "الحلة", "العمارة", "الناصرية",
            "بعقوبة", "السماوة", "الكوت", "كلار", "دهوك", "سنجار"
    };
    public static final double[][] COORDS = {
            {33.3152, 44.3661}, {36.3400, 43.1300}, {30.5085, 47.7835}, {36.1900, 44.0090},
            {33.3500, 43.7860}, {33.4200, 43.3100}, {32.0000, 44.3300}, {32.6160, 44.0240},
            {35.4680, 44.3920}, {35.5610, 45.4350}, {34.5100, 43.7800}, {31.9960, 44.9240},
            {32.0470, 45.1500}, {31.8400, 45.6350}, {30.9630, 46.1010}, {34.1830, 44.0100},
            {31.3110, 45.2730}, {33.2630, 44.9210}, {34.4680, 45.6260}, {36.8690, 42.9880},
            {36.7730, 42.3450}
    };
    public static final double KAABA_LAT = 21.4225, KAABA_LNG = 39.8262;

    /** Initial great-circle bearing (degrees from true north) toward the Kaaba. */
    public static double qibla(double lat, double lng) {
        double p1 = Math.toRadians(lat), p2 = Math.toRadians(KAABA_LAT);
        double dl = Math.toRadians(KAABA_LNG - lng);
        double x = Math.sin(dl);
        double y = Math.cos(p1) * Math.tan(p2) - Math.sin(p1) * Math.cos(dl);
        return (Math.toDegrees(Math.atan2(x, y)) + 360) % 360;
    }
}
