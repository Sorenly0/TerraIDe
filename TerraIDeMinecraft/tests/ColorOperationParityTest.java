import java.util.Random;
import ru.gravityforest.terrainmorph.core.ColorScience;
public final class ColorOperationParityTest {
    private static double wrap(double a) { double turn=Math.PI*2.0;return ((a%turn)+turn)%turn; }
    private static double delta(double a,double b) { double d=wrap(b)-wrap(a);if(d>Math.PI)d-=Math.PI*2;if(d< -Math.PI)d+=Math.PI*2;return d; }
    private static int previousHarmony(int rgb,int anchor,String harmony,int strength) {
        if(strength<=0)return rgb;
        ColorScience.Lab in=ColorScience.toLab(rgb),center=ColorScience.toLab(anchor);
        double hue=in.hue(), anchorHue=center.hue();
        double[] targets=switch(harmony) {
            case "complement"->new double[]{anchorHue,anchorHue+Math.PI};
            case "triad"->new double[]{anchorHue,anchorHue+2*Math.PI/3,anchorHue-2*Math.PI/3};
            case "split_complement"->new double[]{anchorHue,anchorHue+5*Math.PI/6,anchorHue-5*Math.PI/6};
            case "tetrad"->new double[]{anchorHue,anchorHue+Math.PI/2,anchorHue+Math.PI,anchorHue-Math.PI/2};
            case "monochrome"->new double[]{anchorHue};
            default->new double[]{anchorHue-Math.PI/6,anchorHue,anchorHue+Math.PI/6};
        };
        double best=targets[0],smallest=Math.abs(delta(hue,best));
        for(double target:targets) {double diff=Math.abs(delta(hue,target));if(diff<smallest){smallest=diff;best=target;}}
        double amount=Math.max(0,Math.min(100,strength))/100.0;
        double resultHue=hue+delta(hue,best)*amount,chroma=in.chroma();
        return ColorScience.fromLab(new ColorScience.Lab(in.l(),Math.cos(resultHue)*chroma,Math.sin(resultHue)*chroma));
    }
    public static void main(String[] args) {
        Random rnd=new Random(70560);
        String[] styles={"complement","triad","split_complement","tetrad","monochrome","analogous"};
        for(int i=0;i<120000;i++) {
            int rgb=rnd.nextInt(1<<24),anchor=rnd.nextInt(1<<24),strength=rnd.nextInt(101);
            String style=styles[i%styles.length];
            int want=previousHarmony(rgb,anchor,style,strength);
            int have=ColorScience.harmonize(rgb,anchor,style,strength);
            if(want!=have)throw new AssertionError("Harmony output changed");
            if(strength>0 && have!=ColorScience.harmonize(ColorScience.toLab(rgb),ColorScience.toLab(anchor),style,strength))
                throw new AssertionError("Harmony cached output changed");
            int temp=ColorScience.temperature(rgb,true,strength);
            if(temp!=ColorScience.temperature(ColorScience.toLab(rgb),true,strength))throw new AssertionError("Temperature");
            int tone=ColorScience.balance(rgb,anchor,strength);
            if(tone!=ColorScience.balance(ColorScience.toLab(rgb),ColorScience.toLab(anchor),strength))throw new AssertionError("Tone");
        }
        System.out.println("ColorOperationParityTest OK (120000 cases)");
    }
}
