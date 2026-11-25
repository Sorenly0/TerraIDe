import ru.gravityforest.terrainmorph.client.EditorLayout;
import ru.gravityforest.terrainmorph.client.EditorPanelSizing;
import ru.gravityforest.terrainmorph.client.EditorViewport;

public final class EditorResponsiveLayoutTest {
    private static int checks;
    private static void check(boolean ok,String message) {
        checks++;
        if(!ok)throw new AssertionError(message);
    }
    public static void main(String[] args) {
        for(int width=480;width<=2560;width+=16) {
            int rail=EditorLayout.toolListWidth(width);
            int tool=EditorLayout.toolWidth(width);
            int right=EditorLayout.rightWidth(width);
            EditorViewport.Area world=EditorViewport.area(width,Math.max(450,width/2));
            check(rail==84,"Changed tool icon rail: "+width);
            check(tool>=112 && tool<=208,"Tool panel width out of range: "+width);
            check(right>=116 && right<=236,"Right panel width out of range: "+width);
            check(world.width()>0,"World viewport lost: "+width);
            check(world.left()>=rail,"Overlapping world/editor: "+width);
            check(world.right()<EditorLayout.rightX(width),"Viewport overlaps right panel: "+width);
            if(width>=640)
                check(world.width()>=width*0.34,"Viewport too narrow: "+width);
        }
        for(int height=240;height<=1400;height+=13) {
            int normal=EditorPanelSizing.historyHeight(height,false,false);
            int gradient=EditorPanelSizing.historyHeight(height,true,false);
            int expanded=EditorPanelSizing.historyHeight(height,true,true);
            check(normal>=0&&normal<height,"Invalid normal history: "+height);
            check(gradient>=0&&gradient<height,"Invalid gradient history: "+height);
            check(expanded>=gradient,"Expanded history smaller than compact: "+height);
            check(gradient<=220,"Gradient history excessive: "+height);
        }
        System.out.println("PASS: "+checks+" responsive editor layout assertions");
    }
}
