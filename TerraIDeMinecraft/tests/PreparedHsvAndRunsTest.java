import java.util.*;
import ru.gravityforest.terrainmorph.core.*;
public final class PreparedHsvAndRunsTest {
    static final Comparator<GradientHelp.Match> BEST_FIRST=Comparator.comparingDouble(GradientHelp.Match::score).thenComparing(GradientHelp.Match::id);
    static List<GradientHelp.Match> legacy(int chosenRgb,double referenceVariation,int colorWeight,
                                   List<GradientHelp.Sample> samples,int maximum) {
        if(maximum<=0 || samples.isEmpty())return List.of();
        int cw=Math.clamp(colorWeight,0,100);
        int count=Math.min(maximum,samples.size());
        // Highest-scoring match at the head; replacing it costs O(log count).
        // With the eight-card HSV panel, this avoids sorting every eligible block.
        PriorityQueue<GradientHelp.Match> best=new PriorityQueue<>(count,BEST_FIRST.reversed());
        for(GradientHelp.Sample entry:samples) {
            double cd=ColorScience.distance(chosenRgb,entry.rgb());
            double td=Math.abs(referenceVariation-Math.clamp(entry.textureVariation(),0,1));
            double score=(cw/100.0)*Math.min(1,cd/0.45)+(1-cw/100.0)*td;
            GradientHelp.Match candidate=new GradientHelp.Match(entry.id(),entry.rgb(),cd,td,score);
            if(best.size()<count)best.add(candidate);
            else if(BEST_FIRST.compare(candidate,best.peek())<0) {
                best.remove();
                best.add(candidate);
            }
        }
        List<GradientHelp.Match> results=new ArrayList<>(best);
        results.sort(BEST_FIRST);
        return List.copyOf(results);
    }

    static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
    public static void main(String[] args){
        Random random=new Random(776);long queries=0,cells=0,runs=0;
        for(int t=0;t<100;t++){
            var palette=new ArrayList<GradientHelp.Sample>();
            for(int i=0;i<300;i++)palette.add(new GradientHelp.Sample("block"+i,i%5==0?0:random.nextInt(1<<24),random.nextDouble()));
            var prepared=new GradientHelp.Prepared(palette);
            for(int q=0;q<30;q++){
                int rgb=random.nextInt(1<<24),weight=random.nextInt(101),limit=random.nextInt(20);
                double variation=random.nextDouble();
                var expected=legacy(rgb,variation,weight,palette,limit);
                check(expected.equals(prepared.rank(rgb,variation,weight,limit)),"ranking parity");
                var pinned=palette.get(q);
                var withPinned=new ArrayList<GradientHelp.Match>();
                if(limit>0){
                    double w=weight/100.0,cd=ColorScience.distance(rgb,pinned.rgb()),td=Math.abs(variation-pinned.textureVariation());
                    withPinned.add(new GradientHelp.Match(pinned.id(),pinned.rgb(),cd,td,w*Math.min(1,cd/0.45)+(1-w)*td));
                    for(var match:expected){if(withPinned.size()>=limit)break;if(!match.id().equals(pinned.id()))withPinned.add(match);}
                }
                check(withPinned.equals(prepared.rankWithPinned(rgb,variation,weight,pinned,limit)),"pinned parity");
                queries+=2;
            }
            int w=1+random.nextInt(70),h=1+random.nextInt(40);int[] colors=new int[w*h];
            for(int y=0;y<h;y++)for(int x=0;x<w;x++)colors[y*w+x]=x>0&&random.nextInt(5)!=0?colors[y*w+x-1]:random.nextInt(4);
            var memo=new PixelRuns();var encoded=memo.resolve(colors,w,h);
            int[] decoded=new int[colors.length];
            for(var run:encoded)Arrays.fill(decoded,run.row()*w+run.from(),run.row()*w+run.to(),run.color());
            check(Arrays.equals(colors,decoded),"raster parity");
            check(encoded==memo.resolve(colors,w,h),"cached raster identity");
            int[] changed=colors.clone();changed[0]=19;
            check(memo.resolve(changed,w,h).getFirst().color()==19,"new raster");
            cells+=colors.length;runs+=encoded.size();
        }
        System.out.println("PreparedHsvAndRunsTest OK: "+queries+" ranking comparisons; "+cells+" cells -> "+runs+" runs");
    }
}
