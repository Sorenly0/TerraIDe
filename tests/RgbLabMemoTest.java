import java.util.Random;
import ru.gravityforest.terrainmorph.core.ColorScience;
import ru.gravityforest.terrainmorph.core.RgbLabMemo;

public final class RgbLabMemoTest {
    private static void check(ColorScience.Lab a,ColorScience.Lab b) {
        if (Double.doubleToLongBits(a.l()) != Double.doubleToLongBits(b.l())
                || Double.doubleToLongBits(a.a()) != Double.doubleToLongBits(b.a())
                || Double.doubleToLongBits(a.b()) != Double.doubleToLongBits(b.b()))
            throw new AssertionError("Lab changed");
    }
    public static void main(String[] args) {
        RgbLabMemo cache=new RgbLabMemo();
        Random random=new Random(75205);
        for(int i=0;i<200000;i++) {
            int rgb=(i%5==0 ? random.nextInt(1<<24)
                    : new int[]{0,0xffffff,0x888888,0x917b62,0x333d49,0x234567,0x234568}[i%7]);
            ColorScience.Lab expected=ColorScience.toLab(rgb);
            check(expected,cache.get(rgb));
            check(expected,cache.get(rgb));
        }
        System.out.println("RgbLabMemoTest passed: 400000 exact color conversions");
    }
}
