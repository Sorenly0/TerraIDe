package ru.gravityforest.terrainmorph.core;

import java.util.Locale;


public final class ColorScience {
    private ColorScience() { }

    public record Lab(double l, double a, double b) {
        public double chroma() { return Math.hypot(a, b); }
        public double hue() { return Math.atan2(b, a); }
    }

    // A Lab conversion used to evaluate three fractional powers for every RGB
    // pixel. sRGB input channels have just 256 possible values: precompute the
    // exact original transfer function once, without approximation. The result
    // is bit-for-bit identical to calling linear() for each channel separately.
    private static final double[] LINEAR_SRGB = new double[256];
    static {
        for (int channel = 0; channel < LINEAR_SRGB.length; channel++) {
            double x = channel / 255.0;
            LINEAR_SRGB[channel] = x <= 0.04045 ? x / 12.92
                    : Math.pow((x + 0.055) / 1.055, 2.4);
        }
    }
    private static double linear(int channel) { return LINEAR_SRGB[channel]; }
    private static int srgb(double linear) {
        double x = Math.max(0, Math.min(1, linear));
        x = x <= 0.0031308 ? 12.92 * x : 1.055 * Math.pow(x, 1.0 / 2.4) - 0.055;
        return (int) Math.round(x * 255);
    }
    public static Lab toLab(int color) {
        double r = linear(color >> 16 & 255), g = linear(color >> 8 & 255), b = linear(color & 255);
        double l = Math.cbrt(0.4122214708*r + 0.5363325363*g + 0.0514459929*b);
        double m = Math.cbrt(0.2119034982*r + 0.6806995451*g + 0.1073969566*b);
        double s = Math.cbrt(0.0883024619*r + 0.2817188376*g + 0.6299787005*b);
        return new Lab(0.2104542553*l + 0.7936177850*m - 0.0040720468*s,
                1.9779984951*l - 2.4285922050*m + 0.4505937099*s,
                0.0259040371*l + 0.7827717662*m - 0.8086757660*s);
    }
    public static int fromLab(Lab c) {
        double l = Math.pow(c.l() + 0.3963377774*c.a() + 0.2158037573*c.b(), 3);
        double m = Math.pow(c.l() - 0.1055613458*c.a() - 0.0638541728*c.b(), 3);
        double s = Math.pow(c.l() - 0.0894841775*c.a() - 1.2914855480*c.b(), 3);
        return (srgb(4.0767416621*l - 3.3077115913*m + 0.2309699292*s) << 16)
                | (srgb(-1.2684380046*l + 2.6097574011*m - 0.3413193965*s) << 8)
                | srgb(-0.0041960863*l - 0.7034186147*m + 1.7076147010*s);
    }
    public static double distance(int first, int second) {
        return distance(toLab(first),toLab(second));
    }
    /** Same operation order as RGB distance; callers can reuse an existing Lab. */
    public static double distance(Lab x, Lab y) {
        double dl = x.l()-y.l(), da = x.a()-y.a(), db = x.b()-y.b();
        return Math.sqrt(dl*dl + da*da + db*db);
    }
    public static double saturation(int rgb) { return toLab(rgb).chroma(); }
    public static String hex(int color) { return String.format(Locale.ROOT, "#%06X", color & 0xFFFFFF); }

    private static double wrap(double radians) {
        double turn = Math.PI * 2.0;
        return ((radians % turn) + turn) % turn;
    }
    private static double deltaAngle(double from, double to) {
        double d = wrap(to) - wrap(from);
        if (d > Math.PI) d -= Math.PI * 2;
        if (d < -Math.PI) d += Math.PI * 2;
        return d;
    }
    
    public static int harmonize(int rgb, int anchor, String harmony, int strength) {
        if (strength <= 0) return rgb;
        return harmonize(toLab(rgb),toLab(anchor),harmony,strength);
    }

    /** Allocation-free harmony selection: retains legacy target ordering and
     *  strict tie handling, but avoids allocating a double[] for every voxel. */
    public static int harmonize(Lab in, Lab center, String harmony, int strength) {
        double hue = in.hue(), anchorHue = center.hue();
        int count = switch (harmony) {
            case "complement" -> 2;
            case "triad", "split_complement" -> 3;
            case "tetrad" -> 4;
            case "monochrome" -> 1;
            default -> 3;
        };
        double best = harmonyTarget(anchorHue,harmony,0);
        double smallest = Math.abs(deltaAngle(hue,best));
        for (int i=0;i<count;i++) {
            double target = harmonyTarget(anchorHue,harmony,i);
            double difference = Math.abs(deltaAngle(hue,target));
            if (difference < smallest) { smallest = difference; best = target; }
        }
        double amount = Math.max(0, Math.min(100, strength)) / 100.0;
        double resultHue = hue + deltaAngle(hue, best) * amount;
        double chroma = in.chroma();
        return fromLab(new Lab(in.l(), Math.cos(resultHue)*chroma, Math.sin(resultHue)*chroma));
    }

    private static double harmonyTarget(double anchor, String harmony, int index) {
        return switch (harmony) {
            case "complement" -> index == 0 ? anchor : anchor + Math.PI;
            case "triad" -> switch (index) {
                case 0 -> anchor;
                case 1 -> anchor + 2*Math.PI/3;
                default -> anchor - 2*Math.PI/3;
            };
            case "split_complement" -> switch (index) {
                case 0 -> anchor;
                case 1 -> anchor + 5*Math.PI/6;
                default -> anchor - 5*Math.PI/6;
            };
            case "tetrad" -> switch (index) {
                case 0 -> anchor;
                case 1 -> anchor + Math.PI/2;
                case 2 -> anchor + Math.PI;
                default -> anchor - Math.PI/2;
            };
            case "monochrome" -> anchor;
            default -> switch (index) {
                case 0 -> anchor - Math.PI/6;
                case 1 -> anchor;
                default -> anchor + Math.PI/6;
            };
        };
    }

    public static double warmth(int rgb) {
        Lab c = toLab(rgb);
        return c.a() * 0.52 + c.b() * 0.85;
    }
    public static int temperature(int rgb, boolean warm, int strength) {
        return temperature(toLab(rgb),warm,strength);
    }
    public static int temperature(Lab c, boolean warm, int strength) {
        double direction = warm ? 1 : -1;
        double amount = Math.max(0, Math.min(100, strength)) / 100.0;
        
        return fromLab(new Lab(c.l(), c.a() + direction * 0.065 * amount,
                c.b() + direction * 0.105 * amount));
    }
    



    public static int temperatureCandidate(int original, int[] palette,
                                           boolean warmer, int strength, boolean preserveLight) {
        if (strength <= 0 || palette.length == 0) return -1;
        Lab base = toLab(original);
        double baseline = warmth(original);
        double direction = warmer ? 1 : -1;
        double goal = Math.max(0, Math.min(100, strength)) * 0.00125;
        double minAdvance = 0.0025;
        int bestIndex = -1;
        double bestScore = Double.POSITIVE_INFINITY;
        for (int i = 0; i < palette.length; i++) {
            Lab candidate = toLab(palette[i]);
            double advance = (warmth(palette[i]) - baseline) * direction;
            
            if (advance < minAdvance || advance > goal * 2.5 + 0.005) continue;
            double lightnessDiff = Math.abs(candidate.l() - base.l());
            double chromaDiff = Math.abs(candidate.chroma() - base.chroma());
            if (lightnessDiff > (preserveLight ? 0.15 : 0.30)) continue;
            
            double score = Math.abs(advance - goal) * 1.30
                    + lightnessDiff * (preserveLight ? 1.30 : 0.28)
                    + chromaDiff * 0.18;
            if (score < bestScore) { bestScore = score; bestIndex = i; }
        }
        return bestIndex;
    }
    public static int balance(int rgb, int anchor, int strength) {
        return balance(toLab(rgb),toLab(anchor),strength);
    }
    public static int balance(Lab a, Lab b, int strength) {
        double t = Math.max(0, Math.min(100, strength))/100.0;
        return fromLab(new Lab(a.l()+(b.l()-a.l())*t*.7, a.a(), a.b()));
    }
    public static int nearest(int target, int[] colors, int currentIndex) {
        if (colors.length == 0) return -1;
        int chosen = currentIndex >= 0 && currentIndex < colors.length ? currentIndex : 0;
        double best = distance(colors[chosen], target);
        for (int i=0; i<colors.length; i++) {
            double score = distance(colors[i], target);
            if (score + 1e-8 < best) { best=score; chosen=i; }
        }
        return chosen;
    }
}
