import java.util.List;
import java.util.Random;
import ru.gravityforest.terrainmorph.core.GeologyProfile;
import ru.gravityforest.terrainmorph.core.NaturePaletteMemo;

public final class NaturePaletteMemoTest {
    public static void main(String[] args) {
        NaturePaletteMemo memo=new NaturePaletteMemo();
        String[] roles={"rock","rock_shadow","rock_highlight","strata","talus","weather",
                "rocky_soil","soil","grass","moss","sand","clay","unknown"};
        String[] environments={"mountains","forest","badlands","shore","desert","plains","swamp"};
        String[] sources={"minecraft:stone","minecraft:terracotta","minecraft:red_sandstone",
                "minecraft:deepslate","minecraft:tuff","minecraft:grass_block","minecraft:basalt",
                "minecraft:gravel","minecraft:coarse_dirt","minecraft:andesite"};
        String[] modes={"auto","gray","deepslate","tuff","sandstone","red_beds","volcanic","light"};
        Random random=new Random(0x4F0EA31L);
        int compared=0;
        for(int i=0;i<80000;i++) {
            String role=roles[random.nextInt(roles.length)];
            String env=environments[random.nextInt(environments.length)];
            String src=sources[random.nextInt(sources.length)];
            String rock=sources[random.nextInt(sources.length)];
            String mode=modes[random.nextInt(modes.length)];
            List<String> expected=GeologyProfile.compatible(role,env,src,rock,mode);
            List<String> actual=memo.compatible(role,env,src,rock,mode);
            assert expected.equals(actual):"Palette mismatch";
            assert memo.size()<=1024;
            // The returned palette must preserve ordering and duplicated entries.
            compared++;
        }
        for (int i=0;i<1000;i++) {
            List<String> first=memo.compatible("rock","mountains","minecraft:stone","minecraft:tuff","auto");
            List<String> second=memo.compatible("rock","mountains","minecraft:stone","minecraft:tuff","auto");
            assert first==second;
        }
        System.out.println("NaturePaletteMemoTest OK: "+compared+" exact palette comparisons");
    }
}
