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
    private static int encode(double value) {
        double x=Math.clamp(value,0.0,1.0);
        return (int)Math.round(255*(x<=0.0031308 ? 12.92*x : 1.055*Math.pow(x,1.0/2.4)-0.055));
    }
    private static void checkInverse(ColorScience.Lab lab) {
        double l=Math.pow(lab.l()+0.3963377774*lab.a()+0.2158037573*lab.b(),3);
        double m=Math.pow(lab.l()-0.1055613458*lab.a()-0.0638541728*lab.b(),3);
        double s=Math.pow(lab.l()-0.0894841775*lab.a()-1.2914855480*lab.b(),3);
        int reference=(encode(4.0767416621*l-3.3077115913*m+0.2309699292*s)<<16)
                | (encode(-1.2684380046*l+2.6097574011*m-0.3413193965*s)<<8)
                | encode(-0.0041960863*l-0.7034186147*m+1.7076147010*s);
        if(reference!=ColorScience.fromLab(lab))throw new AssertionError("inverse transfer "+lab);
    }
    public static void main(String[] args) {
        for(int i=0;i<255;i++){
            double x=(i+0.5)/255.0;
            double l=Math.cbrt(x<=0.04045?x/12.92:Math.pow((x+0.055)/1.055,2.4));
            for(double value:new double[]{Math.nextDown(l),l,Math.nextUp(l)})
                checkInverse(new ColorScience.Lab(value,0,0));
        }
        Random inverse=new Random(80);
        for(int i=0;i<400000;i++)
            checkInverse(new ColorScience.Lab(inverse.nextDouble(),inverse.nextDouble()-.5,inverse.nextDouble()-.5));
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
        System.out.println("ColorTransferLutTest OK (400000 forward and 400765 inverse checks)");
    }
}
