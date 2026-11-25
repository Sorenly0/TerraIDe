import java.util.*;
import ru.gravityforest.terrainmorph.core.ColorScience;
import ru.gravityforest.terrainmorph.core.GradientHelp;

public final class GradientHelpTopKTest {
    private static final Comparator<GradientHelp.Match> ORDER = Comparator.comparingDouble(GradientHelp.Match::score).thenComparing(GradientHelp.Match::id);

    private static List<GradientHelp.Match> baseline(int rgb, double variation, int colorWeight,
                                                     List<GradientHelp.Sample> input, int maximum) {
        int cw=Math.clamp(colorWeight,0,100);
        List<GradientHelp.Match> out=new ArrayList<>();
        for(GradientHelp.Sample s:input) {
            double cd=ColorScience.distance(rgb,s.rgb());
            double td=Math.abs(variation-Math.clamp(s.textureVariation(),0,1));
            double score=(cw/100.0)*Math.min(1,cd/0.45)+(1-cw/100.0)*td;
            out.add(new GradientHelp.Match(s.id(),s.rgb(),cd,td,score));
        }
        out.sort(ORDER);
        return List.copyOf(out.subList(0,Math.min(Math.max(0,maximum),out.size())));
    }

    public static void main(String[] args) {
        Random random=new Random(712024);
        for(int count:new int[]{0,1,7,8,9,32,128,1000}) {
            List<GradientHelp.Sample> samples=new ArrayList<>();
            for(int i=0;i<count;i++)samples.add(new GradientHelp.Sample(
                    String.format(Locale.ROOT,"block_%06d",i),random.nextInt(1<<24),random.nextDouble()));
            for(int test=0;test<18;test++) {
                int chosen=random.nextInt(1<<24), weight=random.nextInt(101);
                double variation=random.nextDouble();
                for(int top:new int[]{0,1,2,7,8,9,32,count,count+5}) {
                    List<GradientHelp.Match> result=GradientHelp.rank(chosen,variation,weight,samples,top);
                    if(!baseline(chosen,variation,weight,samples,top).equals(result))
                        throw new AssertionError("ranking mismatch, count="+count+", top="+top);
                }
                if(!samples.isEmpty()) {
                    GradientHelp.Sample pinned=samples.get(random.nextInt(samples.size()));
                    List<GradientHelp.Match> result=GradientHelp.rankWithPinned(chosen,variation,weight,samples,pinned,8);
                    if(result.isEmpty()||!result.get(0).id().equals(pinned.id()))throw new AssertionError("pinned lost");
                    if(result.stream().map(GradientHelp.Match::id).distinct().count()!=result.size())throw new AssertionError("duplicate");
                }
            }
        }
        System.out.println("GradientHelpTopKTest OK");
    }
}
