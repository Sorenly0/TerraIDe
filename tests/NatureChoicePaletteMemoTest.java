import java.util.Random;
import ru.gravityforest.terrainmorph.core.NatureBrush;
import ru.gravityforest.terrainmorph.core.NaturePaletteMemo;

/** Existing public nature decisions and memoized decisions must be identical. */
public final class NatureChoicePaletteMemoTest {
    public static void main(String[] args) {
        Random random=new Random(0xCA059L);
        NaturePaletteMemo memo=new NaturePaletteMemo();
        String[] tools={"nature_cliff","nature_forest","nature_moss","nature_shore",
                "nature_talus","nature_strata","nature_transition","nature_weather","nature_grass"};
        String[] environments={"forest","mountains","taiga","desert","badlands","coast","swamp"};
        String[] sources={"minecraft:stone","minecraft:red_sandstone","minecraft:gravel",
                "minecraft:tuff","minecraft:moss_block","minecraft:deepslate","minecraft:grass_block"};
        String[] modes={"auto","gray","sandstone","deepslate","red_beds","volcanic"};
        int count=0;
        for(int i=0;i<16000;i++) {
            NatureBrush.Surface surface=new NatureBrush.Surface(random.nextDouble(92),
                    random.nextDouble(2)-1,random.nextDouble(),random.nextInt(1000)-500,
                    random.nextInt(150)-20,random.nextInt(1000)-500);
            NatureBrush.Context context=new NatureBrush.Context(random.nextDouble(),
                    random.nextDouble(),random.nextDouble(),random.nextDouble(),random.nextDouble());
            NatureBrush.Options options=new NatureBrush.Options(25+random.nextInt(50),
                    random.nextInt(101),3+random.nextInt(30),random.nextInt(101),
                    random.nextInt(101),-64,319,random.nextInt(10000),
                    random.nextInt(31),2+random.nextInt(24),random.nextInt(17)-8);
            String tool=tools[random.nextInt(tools.length)];
            String env=environments[random.nextInt(environments.length)];
            String source=sources[random.nextInt(sources.length)];
            String rock=sources[random.nextInt(sources.length)];
            String mode=modes[random.nextInt(modes.length)];
            NatureBrush.Choice original=NatureBrush.choose(tool,surface,context,options,
                    env,source,rock,mode);
            NatureBrush.Choice cached=NatureBrush.choose(tool,surface,context,options,
                    env,source,rock,mode,memo);
            assert original.equals(cached):"Decision drift on "+i+" "+tool;
            count++;
        }
        System.out.println("NatureChoicePaletteMemoTest passed: "+count+" identical decisions");
    }
}
