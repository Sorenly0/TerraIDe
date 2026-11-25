import java.util.Random;
import ru.gravityforest.terrainmorph.core.ColorScience;

/** Exact compatibility: the original sRGB transfer function has no interpolation. */
public final class ColorTransferLutTest {
    private static double originalLinear(int channel) {
        double x = channel / 255.0;
        return x <= 0.04045 ? x / 12.92 : Math.pow((x + 0.055) / 1.055, 2.4);
    }
    private static ColorScience.Lab referenceLab(int color) {
        double r=originalLinear((color>>16)&255);
        double g=originalLinear((color>>8)&255);
        double b=originalLinear(color&255);
        double l=Math.cbrt(0.4122214708*r+0.5363325363*g+0.0514459929*b);
        double m=Math.cbrt(0.2119034982*r+0.6806995451*g+0.1073969566*b);
        double s=Math.cbrt(0.0883024619*r+0.2817188376*g+0.6299787005*b);
        return new ColorScience.Lab(0.2104542553*l+0.7936177850*m-0.0040720468*s,
                1.9779984951*l-2.4285922050*m+0.4505937099*s,
                0.0259040371*l+0.7827717662*m-0.8086757660*s);
    }
    private static void exact(ColorScience.Lab a,ColorScience.Lab b) {
        if(Double.doubleToRawLongBits(a.l())!=Double.doubleToRawLongBits(b.l())
                || Double.doubleToRawLongBits(a.a())!=Double.doubleToRawLongBits(b.a())
                || Double.doubleToRawLongBits(a.b())!=Double.doubleToRawLongBits(b.b()))
            throw new AssertionError("Lab bits changed: "+a+" vs "+b);
    }
    public static void main(String[] args) {
        Random random=new Random(70560);
        for(int i=0;i<400000;i++) {
            int color=i<256 ? (i<<16)|(i<<8)|i : random.nextInt(1<<24);
            exact(referenceLab(color),ColorScience.toLab(color));
            if((i&1023)==0) {
                int other=random.nextInt(1<<24);
                double old=ColorScience.distance(referenceLab(color),referenceLab(other));
                double now=ColorScience.distance(color,other);
                if(Double.doubleToRawLongBits(old)!=Double.doubleToRawLongBits(now))
                    throw new AssertionError("Color distance changed");
            }
        }
        System.out.println("ColorTransferLutTest OK (400000 exact RGB/Lab checks)");
    }
}
